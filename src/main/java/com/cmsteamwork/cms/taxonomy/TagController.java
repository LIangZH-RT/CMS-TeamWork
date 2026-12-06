package com.cmsteamwork.cms.taxonomy;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.aop.OperationLog;
import com.cmsteamwork.cms.security.RequiresPermission;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.taxonomy.dto.TagCreateRequest;
import com.cmsteamwork.cms.taxonomy.dto.TagRenameRequest;
import com.cmsteamwork.cms.taxonomy.dto.TagView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标签接口 #24～#27（<b>归属 F</b>，api-spec §9.5～§9.8）。
 *
 * <p>标签对全体编辑开放：创建、改名、删除都不限制创建人（BR-TAX-005），
 * 只受「被未删除文章引用时不能改名 / 删除」这一条引用保护约束。
 */
@RestController
@RequestMapping("/api/tags")
public class TagController {

    private final TaxonomyService taxonomyService;

    public TagController(TaxonomyService taxonomyService) {
        this.taxonomyService = taxonomyService;
    }

    /** #24 标签列表：{@code keyword} 模糊匹配名称，分页，{@code sort=name,asc} / {@code created_at,desc}。 */
    @GetMapping
    @RequiresPermission("tag:read")
    public ApiResponse<PageResult<TagView>> list(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(name = "sort", required = false) String sort) {
        return ApiResponse.ok(taxonomyService.listTags(keyword, page, pageSize, sort));
    }

    /** #25 创建标签，成功 201。 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("tag:create")
    @OperationLog(module = "TAX", operation = "TAG_CREATE",
            targetType = "TAG", targetId = "#result?.data()?.id()")
    public ApiResponse<TagView> create(@RequestBody TagCreateRequest request) {
        return ApiResponse.ok(taxonomyService.createTag(request.name()));
    }

    /** #26 修改标签名称。 */
    @PutMapping("/{id}")
    @RequiresPermission("tag:update")
    @OperationLog(module = "TAX", operation = "TAG_UPDATE",
            targetType = "TAG", targetId = "#id")
    public ApiResponse<TagView> rename(@PathVariable("id") long id,
                                       @RequestBody TagRenameRequest request) {
        return ApiResponse.ok(taxonomyService.renameTag(id, request.name()));
    }

    /** #27 删除标签（逻辑删除）。 */
    @DeleteMapping("/{id}")
    @RequiresPermission("tag:delete")
    @OperationLog(module = "TAX", operation = "TAG_DELETE",
            targetType = "TAG", targetId = "#id")
    public ApiResponse<Void> delete(@PathVariable("id") long id) {
        taxonomyService.deleteTag(id);
        return ApiResponse.ok();
    }
}
