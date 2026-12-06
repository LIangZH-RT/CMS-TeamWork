package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.dto.ArticleCountsView;
import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * #32 按状态计数（api-spec §6.9；<b>归属 A</b>，取数复用 C 的 {@link ArticleQueryService}）。
 *
 * <p><b>为什么必须复用 {@link ArticleFilter}：</b>X-ISO-03 要求同一组筛选参数传给 #6 与 #32 时，
 * #32 的 {@code total} 等于 #6 不带 {@code status} 时的 {@code total}。两处各自拼条件，
 * 迟早在某个参数上分叉，而分叉之后没有任何东西会报错——分页总数正是 BR-SEARCH-003
 * 要堵的侧信道，不能靠两份代码「保持一致」。
 *
 * <p>参数解析与 #6 完全相同：控制器只做参数绑定，校验与白名单在 {@link ArticleFilter#of}；
 * {@code status}、{@code page}、{@code page_size}、{@code sort} 不在签名里，因此传入也被忽略
 * （api-spec §6.9 的参数表没有这四项）。
 *
 * <p><b>路由冲突：</b>{@code /api/articles/counts} 与 {@code /api/articles/{id}} 同前缀。
 * Spring MVC 里字面量优先于路径变量，因此 {@code counts} 一定落到本方法；
 * {@code {id}} 只匹配数字形式的请求（{@code long} 转换失败会落到 400 而不是本方法）。
 */
@RestController
@RequestMapping("/api/articles")
public class ArticleCountsController {

    private final ArticleQueryService queryService;
    private final ArticleScopeResolver scopeResolver;

    public ArticleCountsController(ArticleQueryService queryService, ArticleScopeResolver scopeResolver) {
        this.queryService = queryService;
        this.scopeResolver = scopeResolver;
    }

    /**
     * #32 按状态计数。权限点 {@code article:read}；归属过滤与 #6 共用
     * {@code ArticleFilter} + {@code ArticleScopeResolver}（编辑只看本人，管理员看全部）。
     */
    @GetMapping("/counts")
    @RequiresPermission("article:read")
    public ApiResponse<ArticleCountsView> counts(
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @RequestParam(name = "tag_ids", required = false) List<Long> tagIds,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "title", required = false) String title,
            @RequestParam(name = "author_id", required = false) Long authorId,
            @RequestParam(name = "created_from", required = false) String createdFrom,
            @RequestParam(name = "created_to", required = false) String createdTo,
            @RequestParam(name = "updated_from", required = false) String updatedFrom,
            @RequestParam(name = "updated_to", required = false) String updatedTo,
            @RequestParam(name = "published_from", required = false) String publishedFrom,
            @RequestParam(name = "published_to", required = false) String publishedTo) {

        // title 是 keyword 的旧别名（v2.6，api-spec §17），两者同时出现时以 keyword 为准——同 #6
        String resolvedKeyword = keyword != null ? keyword : title;
        ArticleFilter filter = ArticleFilter.of(null, categoryId, tagIds, resolvedKeyword, authorId,
                createdFrom, createdTo, updatedFrom, updatedTo, publishedFrom, publishedTo,
                null, 1, 1);

        return ApiResponse.ok(toView(queryService.countByStatus(filter, scopeResolver.current())));
    }

    /**
     * 把「固定 6 键、没有文章的状态补 0」的计数映射折成 {@code {by_status, total}}（api-spec §6.9）。
     *
     * <p>{@code total} 由 6 项相加得出，而不是另发一条 COUNT：两者必然一致，
     * 不会出现「标签页显示 11、总数显示 12」这种只有用户能看出来的分叉。
     */
    private static ArticleCountsView toView(Map<String, Long> byStatus) {
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new ArticleCountsView(byStatus, total);
    }
}
