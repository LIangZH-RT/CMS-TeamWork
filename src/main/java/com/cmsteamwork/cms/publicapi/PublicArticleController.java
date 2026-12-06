package com.cmsteamwork.cms.publicapi;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.publicapi.dto.PublicArticleDetail;
import com.cmsteamwork.cms.publicapi.dto.PublicArticlePage;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 博客前台公开接口（<b>归属 A</b>；匿名、只读，api-spec §11）。
 *
 * <p>方法上都<b>没有</b> {@code @RequiresPermission}：这两条路由已在 B 的
 * {@code AuthzWhitelist} 登记为匿名入口，{@code PermissionCoverageChecker} 不会报缺注解。
 *
 * <p>不接受任何影响可见性的参数（INV-10）：query 里的 {@code status}、{@code author_id}
 * 一律被忽略——不是「拒绝」，SRS 要求忽略。这里的做法是<b>方法签名里根本没有这两个参数</b>，
 * 未声明的查询参数 Spring MVC 不会绑定，所以也不存在「有人顺手加一个」的入口。
 *
 * <p>返回值只经 {@link PublicArticleService} 的白名单 DTO：即使将来映射多查了列，
 * 序列化器也看不到它们（SRS §8.2）。
 */
@RestController
@RequestMapping("/api/public/articles")
public class PublicArticleController {

    private final PublicArticleService service;

    public PublicArticleController(PublicArticleService service) {
        this.service = service;
    }

    /**
     * #30 已发布文章列表。
     *
     * <p>{@code sort} 用 {@code List<String>} 接收，与后台 #6 的 form + explode 序列化一致
     * （{@code sort=published_at,desc}，可重复）；不写成 {@code String} 再手工切分，
     * 是为了让「重复传多个 sort」与契约的数组形态保持一致。
     */
    @GetMapping
    public ApiResponse<PublicArticlePage> list(
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize,
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @RequestParam(name = "tag_ids", required = false) List<Long> tagIds,
            @RequestParam(name = "sort", required = false) List<String> sort,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "with_facets", required = false) String withFacets) {
        PublicArticleQuery query = PublicArticleQuery.of(categoryId, tagIds, sort, q, page, pageSize, withFacets);
        return ApiResponse.ok(service.list(query));
    }

    /** #31 已发布文章详情。不存在与非已发布返回逐字节相同的 404（INV-09、api-spec §11.2）。 */
    @GetMapping("/{id}")
    public ApiResponse<PublicArticleDetail> detail(@PathVariable("id") long id) {
        return ApiResponse.ok(service.detail(id));
    }
}
