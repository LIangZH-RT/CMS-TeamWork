package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 文章列表的筛选条件（#6 / #8 共用，另供 A 的 #32 计数复用；api-spec §6.1、BR-SEARCH-001～008）。
 *
 * <p>把「参数解析 + 白名单校验」集中在这里，是为了让列表、计数两条路径拿到<b>同一份</b>条件对象：
 * X-ISO-03 要求分页总数与筛选结果基于同一过滤后的结果集，如果两边各自拼条件，迟早会不一致。
 *
 * <p>排序走白名单（BR-SEARCH-007）：只接受 {@code 字段,方向} 形式，字段限于
 * {@code updated_at} / {@code created_at} / {@code published_at} / {@code title} / {@code id}；
 * 其余一律 {@code 400 SORT_FIELD_INVALID}。生成 SQL 片段时用的是映射表里的常量，
 * 不拼接用户输入，因此不存在注入面。
 *
 * <p>关键字匹配 <b>标题或摘要</b>，不检索正文（BR-SEARCH-001）；{@code \}、{@code %}、{@code _}
 * 先转义再 LIKE（ESCAPE '\'），按字面匹配，长度上限 100 个码点（同 #30 的 {@code q}）。
 */
public final class ArticleFilter {

    /** 关键字长度上限（Unicode 码点），与公开列表 #30 的 {@code q} 同一口径。 */
    private static final int MAX_KEYWORD_LENGTH = 100;

    /** 排序字段白名单：接口字段名 → SQL 列。顺序即契约顺序，不要随意增删（BR-SEARCH-007）。 */
    private static final Map<String, String> SORT_COLUMNS = new LinkedHashMap<>();

    static {
        SORT_COLUMNS.put("updated_at", "a.updated_at");
        SORT_COLUMNS.put("created_at", "a.created_at");
        SORT_COLUMNS.put("published_at", "a.published_at");
        SORT_COLUMNS.put("title", "a.title");
        SORT_COLUMNS.put("id", "a.id");
    }

    private final List<String> statuses;
    private final Long categoryId;
    private final List<Long> tagIds;
    private final String keywordEscaped;
    private final Long authorId;
    private final LocalDateTime createdFrom;
    private final LocalDateTime createdTo;
    private final LocalDateTime updatedFrom;
    private final LocalDateTime updatedTo;
    private final LocalDateTime publishedFrom;
    private final LocalDateTime publishedTo;
    private final String orderBy;
    private final int page;
    private final int pageSize;

    private ArticleFilter(List<String> statuses, Long categoryId, List<Long> tagIds, String keywordEscaped,
                          Long authorId, LocalDateTime createdFrom, LocalDateTime createdTo,
                          LocalDateTime updatedFrom, LocalDateTime updatedTo,
                          LocalDateTime publishedFrom, LocalDateTime publishedTo,
                          String orderBy, int page, int pageSize) {
        this.statuses = statuses;
        this.categoryId = categoryId;
        this.tagIds = tagIds;
        this.keywordEscaped = keywordEscaped;
        this.authorId = authorId;
        this.createdFrom = createdFrom;
        this.createdTo = createdTo;
        this.updatedFrom = updatedFrom;
        this.updatedTo = updatedTo;
        this.publishedFrom = publishedFrom;
        this.publishedTo = publishedTo;
        this.orderBy = orderBy;
        this.page = page;
        this.pageSize = pageSize;
    }

    /**
     * 解析查询参数。任何格式问题（时间不带偏移、排序不在白名单、页码越界）返回 400。
     *
     * @param statuses 状态代码，可多值；非法代码按参数错误处理
     */
    public static ArticleFilter of(List<String> statuses, Long categoryId, List<Long> tagIds, String keyword,
                                   Long authorId,
                                   String createdFrom, String createdTo,
                                   String updatedFrom, String updatedTo,
                                   String publishedFrom, String publishedTo,
                                   List<String> sorts, Integer page, Integer pageSize) {
        int resolvedPage = page == null ? 1 : page;
        int resolvedPageSize = pageSize == null ? 20 : pageSize;
        if (resolvedPage < 1 || resolvedPageSize < 1 || resolvedPageSize > 100) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }

        List<String> resolvedStatuses = null;
        if (statuses != null && !statuses.isEmpty()) {
            resolvedStatuses = new ArrayList<>(statuses.size());
            for (String raw : statuses) {
                String code = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
                if (!isKnownStatus(code)) {
                    throw new ApiException(ErrorCode.PARAM_INVALID);
                }
                resolvedStatuses.add(code);
            }
        }

        List<Long> resolvedTags = null;
        if (tagIds != null && !tagIds.isEmpty()) {
            // 去重：交集语义下重复标签没有意义，还会让 COUNT(DISTINCT) 的比较基数出错
            resolvedTags = new ArrayList<>(new LinkedHashSet<>(tagIds));
        }

        return new ArticleFilter(
                resolvedStatuses,
                categoryId,
                resolvedTags,
                escapeKeyword(keyword),
                authorId,
                parseTime(createdFrom),
                parseTime(createdTo),
                parseTime(updatedFrom),
                parseTime(updatedTo),
                parseTime(publishedFrom),
                parseTime(publishedTo),
                orderBy(sorts),
                resolvedPage,
                resolvedPageSize);
    }

    /** 去掉状态条件后的副本：#32 要按状态分组，不能把「筛某个状态」当成计数条件。 */
    public ArticleFilter withoutStatus() {
        return new ArticleFilter(null, categoryId, tagIds, keywordEscaped, authorId,
                createdFrom, createdTo, updatedFrom, updatedTo, publishedFrom, publishedTo,
                orderBy, page, pageSize);
    }

    public long offset() {
        return (long) (page - 1) * pageSize;
    }

    private static boolean isKnownStatus(String code) {
        return switch (code) {
            case "DRAFT", "PENDING_REVIEW", "REJECTED", "SCHEDULED", "PUBLISHED", "UNPUBLISHED" -> true;
            default -> false;
        };
    }

    /**
     * 输入时间<b>必须带时区偏移</b>（SRS §5.5、api-spec §1.3），否则 400；
     * 偏移不同但表示同一时刻的输入按同一时刻比较，统一换算成 UTC 的 {@link LocalDateTime}。
     */
    private static LocalDateTime parseTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(raw.trim()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
    }

    /**
     * 排序解析。默认 {@code updated_at,desc}；末尾固定追加 {@code a.id ASC} 保证分页稳定
     * （BR-SEARCH-007）。{@code id} 已在列表里时不重复追加。
     */
    private static String orderBy(List<String> sorts) {
        List<String> items = new ArrayList<>();
        boolean idIncluded = false;
        if (sorts != null) {
            for (String raw : sorts) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String[] parts = raw.split(",", -1);
                if (parts.length != 2) {
                    throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
                }
                String field = parts[0].trim().toLowerCase(Locale.ROOT);
                String direction = parts[1].trim().toLowerCase(Locale.ROOT);
                String column = SORT_COLUMNS.get(field);
                if (column == null || (!"asc".equals(direction) && !"desc".equals(direction))) {
                    throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
                }
                items.add(column + " " + direction.toUpperCase(Locale.ROOT));
                idIncluded |= "id".equals(field);
            }
        }
        if (items.isEmpty()) {
            items.add(SORT_COLUMNS.get("updated_at") + " DESC");
        }
        if (!idIncluded) {
            items.add(SORT_COLUMNS.get("id") + " ASC");
        }
        return String.join(", ", items);
    }

    /** 去首尾空白；空视为未传；长度按码点计算；转义 LIKE 元字符后返回。 */
    private static String escapeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.codePointCount(0, trimmed.length()) > MAX_KEYWORD_LENGTH) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return trimmed
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    public List<String> getStatuses() { return statuses; }

    public Long getCategoryId() { return categoryId; }

    public List<Long> getTagIds() { return tagIds; }

    /** 标签交集比较的基数（去重后的个数）：XML 里用 {@code COUNT(DISTINCT tag_id) = tagCount}。 */
    public int getTagCount() { return tagIds == null ? 0 : tagIds.size(); }

    public String getKeywordEscaped() { return keywordEscaped; }

    public Long getAuthorId() { return authorId; }

    public LocalDateTime getCreatedFrom() { return createdFrom; }

    public LocalDateTime getCreatedTo() { return createdTo; }

    public LocalDateTime getUpdatedFrom() { return updatedFrom; }

    public LocalDateTime getUpdatedTo() { return updatedTo; }

    public LocalDateTime getPublishedFrom() { return publishedFrom; }

    public LocalDateTime getPublishedTo() { return publishedTo; }

    public String getOrderBy() { return orderBy; }

    public int getPage() { return page; }

    public int getPageSize() { return pageSize; }
}
