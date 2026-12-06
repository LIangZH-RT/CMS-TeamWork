package com.cmsteamwork.cms.publicapi;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * 公开列表 #30 的查询参数（api-spec §11.1）。
 *
 * <p><b>这个类只解析「不改变可见性」的参数。</b>它与后台 #6 的 {@code ArticleFilter} 刻意分开：
 * 后者接受 {@code status} / {@code author_id} 这类筛选，其中 {@code status} 会改变可见范围；
 * 公开接口要求「未知参数忽略」，若复用同一套绑定，某天有人把 {@code status} 加进来，
 * 公开面就会跟着扩大。字段里根本没有它们，是 INV-10 在类型层面的落点。
 *
 * <p>可见性由 {@code ArticleScopeBinder} 设成 {@code PUBLIC}、再由
 * {@code ArticleOwnershipInterceptor} 追加 {@code status = 'PUBLISHED'}，本类不参与。
 *
 * <p>校验口径与契约 mock（{@code web/mock/handlers.js}）逐条一致，避免 M4 去 mock 时
 * 前后端对同一请求给出不同结果：
 * <ul>
 *   <li>{@code page} ≥ 1、{@code page_size} 1～100，否则 {@code 400 40000}；</li>
 *   <li>{@code sort} 只接受 {@code published_at,asc|desc}（可重复，最后一个生效），否则 {@code 400 40018}；</li>
 *   <li>{@code q} 去首尾空白、空串视为未传、超过 100 个码点 {@code 400 40000}，
 *       {@code \ % _} 先转义再拼 {@code %…%}；</li>
 *   <li>{@code with_facets} 只接受字面量 {@code true} / {@code false}，其余 {@code 400 40000}。</li>
 * </ul>
 */
public final class PublicArticleQuery {

    /** 与 #6 的 {@code keyword}、mock 的 {@code Q_MAX} 同一口径（api-spec §11.1）。 */
    private static final int MAX_KEYWORD_CODE_POINTS = 100;

    private final int page;
    private final int pageSize;
    private final Long categoryId;
    private final List<Long> tagIds;
    private final String keywordLike;
    private final boolean publishedAsc;
    private final boolean withFacets;

    private PublicArticleQuery(int page, int pageSize, Long categoryId, List<Long> tagIds,
                               String keywordLike, boolean publishedAsc, boolean withFacets) {
        this.page = page;
        this.pageSize = pageSize;
        this.categoryId = categoryId;
        this.tagIds = tagIds;
        this.keywordLike = keywordLike;
        this.publishedAsc = publishedAsc;
        this.withFacets = withFacets;
    }

    /**
     * 解析并校验查询参数。任何格式问题抛 {@link ApiException}，由全局异常处理转成固定响应体。
     */
    public static PublicArticleQuery of(Long categoryId, List<Long> tagIds, List<String> sort, String q,
                                        Integer page, Integer pageSize, String withFacets) {
        int resolvedPage = page == null ? 1 : page;
        int resolvedPageSize = pageSize == null ? 20 : pageSize;
        if (resolvedPage < 1 || resolvedPageSize < 1 || resolvedPageSize > 100) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }

        // api-spec §11.1 实现口径（v0.3）：空值按「未传」，但「非空且格式非法」（`category_id=0`）是 400。
        // 不校验就会返回 200 空列表，与契约 mock 的 ID_RE 判定不一致——M4 去 mock 时同一请求两侧两种结果。
        if (categoryId != null && categoryId <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }

        List<Long> resolvedTags = null;
        if (tagIds != null && !tagIds.isEmpty()) {
            // 交集语义下重复标签没有意义，还会让 COUNT(DISTINCT) 的比较基数出错（api-spec §11.1）。
            // null 来自 `tag_ids=` 这类空值（Spring 把空串转成 null），按「未传」处理，与契约 mock 一致。
            List<Long> cleaned = tagIds.stream().filter(java.util.Objects::nonNull).toList();
            if (cleaned.stream().anyMatch(id -> id <= 0)) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
            if (!cleaned.isEmpty()) {
                resolvedTags = new ArrayList<>(new LinkedHashSet<>(cleaned));
            }
        }

        return new PublicArticleQuery(
                resolvedPage,
                resolvedPageSize,
                categoryId,
                resolvedTags,
                toLikePattern(q),
                parsePublishedAsc(sort),
                parseWithFacets(withFacets));
    }

    /** 排序方向。公开列表只允许按 {@code published_at} 排（BR-SEARCH-007）；同时间按 id 同向排保证稳定分页。 */
    public boolean isPublishedAsc() {
        return publishedAsc;
    }

    public boolean isWithFacets() {
        return withFacets;
    }

    /** XML 里以 {@code #{q.offset}} 引用，必须是 {@code getOffset} 形式（MyBatis 走 JavaBean 约定）。 */
    public long getOffset() {
        return (long) (page - 1) * pageSize;
    }

    private static boolean parsePublishedAsc(List<String> sort) {
        boolean asc = false;
        if (sort == null) {
            return asc;
        }
        for (String raw : sort) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String[] parts = raw.split(",", -1);
            if (parts.length != 2) {
                throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
            }
            String field = parts[0].trim().toLowerCase(Locale.ROOT);
            String direction = parts[1].trim().toLowerCase(Locale.ROOT);
            if (!"published_at".equals(field) || (!"asc".equals(direction) && !"desc".equals(direction))) {
                throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
            }
            asc = "asc".equals(direction);
        }
        return asc;
    }

    /**
     * 只接受字面量 {@code true} / {@code false}（api-spec §11.1）。
     *
     * <p>不做 {@code Boolean.parseBoolean} 的宽松解析：它会把 {@code "1"}、{@code "yes"} 一律当成 false，
     * 前端写错参数时页面看起来正常、导航却永远不返回。空串（{@code ?with_facets=}）同样按「其他取值」处理，
     * 与契约 mock 一致。
     */
    private static boolean parseWithFacets(String raw) {
        if (raw == null) {
            return false;
        }
        return switch (raw.trim()) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new ApiException(ErrorCode.PARAM_INVALID);
        };
    }

    /**
     * 把用户关键字转成可以直接塞进 {@code LIKE … ESCAPE '\'} 的模式串。
     *
     * <p><b>先转义再拼 {@code %}，不要写成 {@code LIKE CONCAT('%', #{q}, '%')}</b>：
     * 那样 {@code q=%} 会被当成通配符，返回全部文章；这里 {@code %} 在拼接前已变成 {@code \%}。
     */
    static String toLikePattern(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.codePointCount(0, trimmed.length()) > MAX_KEYWORD_CODE_POINTS) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        String escaped = trimmed
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    public int getPage() { return page; }

    public int getPageSize() { return pageSize; }

    public Long getCategoryId() { return categoryId; }

    public List<Long> getTagIds() { return tagIds; }

    /** 标签交集比较的基数（去重后个数）：XML 里用 {@code COUNT(DISTINCT tag_id) = tagCount}。 */
    public int getTagCount() { return tagIds == null ? 0 : tagIds.size(); }

    public String getKeywordLike() { return keywordLike; }

    /** LIMIT 的条数；不用 {@code getPageSize} 是为了在 XML 里读起来与 {@code offset} 对称。 */
    public int getLimit() { return pageSize; }
}
