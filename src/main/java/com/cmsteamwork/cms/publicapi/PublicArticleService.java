package com.cmsteamwork.cms.publicapi;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.publicapi.dto.CategoryBrief;
import com.cmsteamwork.cms.publicapi.dto.PublicArticleDetail;
import com.cmsteamwork.cms.publicapi.dto.PublicArticleListItem;
import com.cmsteamwork.cms.publicapi.dto.PublicArticlePage;
import com.cmsteamwork.cms.publicapi.dto.PublicArticleRow;
import com.cmsteamwork.cms.publicapi.dto.PublicCategoryNode;
import com.cmsteamwork.cms.publicapi.dto.PublicFacets;
import com.cmsteamwork.cms.publicapi.dto.TagBrief;
import com.cmsteamwork.cms.publicapi.dto.TagRow;
import com.cmsteamwork.cms.publicapi.mapper.PublicArticleMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 公开读侧：#30 列表（含 {@code with_facets}、{@code q}）与 #31 详情（<b>归属 A</b>）。
 *
 * <p>三条与安全直接相关的约定：
 * <ol>
 *   <li><b>这里不判断可见性。</b>SQL 里没有 {@code status} 条件，也不接受任何影响可见性的参数；
 *       可见性由 {@code ArticleScopeBinder}（PUBLIC scope）与 {@code ArticleOwnershipInterceptor}
 *       （追加 {@code status = 'PUBLISHED'}）在数据层完成（INV-10、arch §5.5）。
 *       因此「未发布 / 已下架 / 已删除」的文章到这里只剩两种结果：查不到、或有数据。</li>
 *   <li><b>查不到一律 404，且与「不存在」同一响应体</b>（INV-09、api-spec §11.2）。</li>
 *   <li><b>白名单是组装这一层。</b>映射行里即使多查了列，输出结构里根本没有对应字段
 *       （SRS §8.2、api-spec §4.14）。</li>
 * </ol>
 *
 * <p>列表固定 4 条 SQL（计数、当页、当页标签、可选的导航聚合），与页大小无关。
 */
@Service
public class PublicArticleService {

    private static final String MEDIA_URL_PREFIX = "/api/media/";

    /** 排序白名单的唯一取值：公开列表只允许按发布时间排（BR-SEARCH-007）。 */
    private static final String ORDER_COLUMN = "a.published_at";

    private final PublicArticleMapper mapper;

    public PublicArticleService(PublicArticleMapper mapper) {
        this.mapper = mapper;
    }

    /** #30 公开列表。{@code total} 与列表项基于同一组过滤条件（X-ISO-03）。 */
    public PublicArticlePage list(PublicArticleQuery query) {
        long total = mapper.count(query);
        PublicFacets facets = query.isWithFacets() ? facets() : null;
        if (total == 0) {
            return new PublicArticlePage(List.of(), query.getPage(), query.getPageSize(), 0, facets);
        }

        String direction = query.isPublishedAsc() ? "ASC" : "DESC";
        List<PublicArticleRow> rows = mapper.selectPage(query, ORDER_COLUMN, direction);
        Map<Long, List<TagBrief>> tags = rows.isEmpty()
                ? Map.of()
                : loadTags(rows.stream().map(PublicArticleRow::getId).toList());

        List<PublicArticleListItem> items = new ArrayList<>(rows.size());
        for (PublicArticleRow row : rows) {
            items.add(toListItem(row, tags.getOrDefault(row.getId(), List.of())));
        }
        return new PublicArticlePage(items, query.getPage(), query.getPageSize(), total, facets);
    }

    /**
     * #31 公开详情。查不到就抛 {@link ErrorCode#NOT_FOUND}，与「文章不存在」同一个响应体（INV-09）。
     *
     * <p>未发布、已下架、已删除的情况由 scope 拦截器在 SQL 层挡掉，到这里只剩两种结果：
     * 有数据 / 没数据。
     */
    public PublicArticleDetail detail(long id) {
        PublicArticleRow row = mapper.selectPublicArticle(id);
        if (row == null) {
            // 不存在 / 未发布 / 已删除 一律同一个 404（INV-09、api-spec §11.2）
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        List<TagBrief> tags = mapper.selectTagsOf(id).stream()
                .map(tag -> new TagBrief(tag.getTagId(), tag.getName()))
                .toList();
        PublicArticleListItem base = toListItem(row, tags);
        String audioUrl = row.getAudioMediaId() == null ? null : MEDIA_URL_PREFIX + row.getAudioMediaId();
        return PublicArticleDetail.from(base, row.getContent(), audioUrl);
    }

    /**
     * 导航聚合（api-spec §4.14 {@code PublicFacets}）。
     *
     * <p>与列表同一查询口径：被<b>已发布</b>文章引用即计入，下架后立即消失——不缓存、不单独维护。
     * 聚合范围与本次筛选、分页无关，所以这里不接收 {@link PublicArticleQuery}。
     */
    private PublicFacets facets() {
        List<PublicCategoryNode> categories = PublicCategoryTree.build(mapper.selectReferencedCategories());
        List<TagBrief> tags = mapper.selectReferencedTags().stream()
                .map(tag -> new TagBrief(tag.getId(), tag.getName()))
                .sorted(Comparator.comparing(TagBrief::id))
                .toList();
        return new PublicFacets(categories, tags);
    }

    private PublicArticleListItem toListItem(PublicArticleRow row, List<TagBrief> tags) {
        CategoryBrief category = new CategoryBrief(row.getCategoryId(), row.getCategoryName());
        String coverUrl = row.getCoverMediaId() == null ? null : MEDIA_URL_PREFIX + row.getCoverMediaId();
        return new PublicArticleListItem(
                row.getId(),
                row.getTitle(),
                row.getExcerpt() == null ? "" : row.getExcerpt(),
                coverUrl,
                category,
                tags,
                row.getPublishedAt());
    }

    /** 一页的标签一次性取回，避免 N+1（投影与 DTO 都留在本包内，不反向依赖 article/）。 */
    private Map<Long, List<TagBrief>> loadTags(Collection<Long> articleIds) {
        Map<Long, List<TagBrief>> grouped = new HashMap<>();
        for (TagRow row : mapper.selectTagsOfArticles(articleIds)) {
            grouped.computeIfAbsent(row.getArticleId(), key -> new ArrayList<>())
                    .add(new TagBrief(row.getTagId(), row.getName()));
        }
        return grouped;
    }
}
