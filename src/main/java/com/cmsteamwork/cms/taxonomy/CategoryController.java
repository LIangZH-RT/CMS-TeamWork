package com.cmsteamwork.cms.taxonomy;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.aop.OperationLog;
import com.cmsteamwork.cms.common.enums.CategoryStatus;
import com.cmsteamwork.cms.security.RequiresPermission;
import com.cmsteamwork.cms.taxonomy.dto.CategoryCreateRequest;
import com.cmsteamwork.cms.taxonomy.dto.CategorySortRequest;
import com.cmsteamwork.cms.taxonomy.dto.CategoryUpdateRequest;
import com.cmsteamwork.cms.taxonomy.dto.CategoryView;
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

import java.util.List;

/**
 * 分类接口 #20～#23、#38、#39（<b>归属 F</b>，api-spec §9.1～§9.4.2）。
 *
 * <p>权限全部声明在方法上，由 B 的 {@code PermissionAspect} 判定：
 * 编辑持有 {@code category:read}，写操作需要管理员（对应权限点 EDITOR 没有，
 * 失败统一 404，不返回 403）。CSRF 由 {@code CsrfInterceptor} 校验，不在方法里判。
 *
 * <p>{@code PUT /api/categories/sort} 与 {@code PUT /api/categories/{id}} 的路径
 * 在 Spring MVC 里按「字面量优先于变量」匹配，不会把 {@code sort} 当成 id。
 *
 * <p>操作日志（architecture.md §5.7、BR-OPLOG-001）：五个写接口标了 {@link OperationLog}，
 * 模块 {@code TAX}。批量排序（#39）不填 {@code targetId}（schema §6.3：批量操作 {@code target_id} 为空）。
 */
@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final TaxonomyService taxonomyService;

    public CategoryController(TaxonomyService taxonomyService) {
        this.taxonomyService = taxonomyService;
    }

    /** #20 分类树；{@code status=ENABLED} 只返回启用分类（父停用时子分类一并隐藏）。 */
    @GetMapping
    @RequiresPermission("category:read")
    public ApiResponse<List<CategoryView>> list(
            @RequestParam(name = "status", required = false) CategoryStatus status) {
        return ApiResponse.ok(taxonomyService.categoryTree(status));
    }

    /** #21 创建分类，成功 201。 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("category:create")
    @OperationLog(module = "TAX", operation = "CATEGORY_CREATE",
            targetType = "CATEGORY", targetId = "#result?.data()?.id()")
    public ApiResponse<CategoryView> create(@RequestBody CategoryCreateRequest request) {
        return ApiResponse.ok(taxonomyService.createCategory(request));
    }

    /**
     * #39 同级批量排序。
     *
     * <p>必须放在 {@code /{id}} 之前只是可读性考虑；匹配由 Spring 的字面量优先级决定，
     * 与声明顺序无关。
     */
    @PutMapping("/sort")
    @RequiresPermission("category:update")
    @OperationLog(module = "TAX", operation = "CATEGORY_SORT", targetType = "CATEGORY")
    public ApiResponse<List<CategoryView>> sort(@RequestBody CategorySortRequest request) {
        return ApiResponse.ok(taxonomyService.sortCategories(request));
    }

    /** #22 修改名称与父分类。 */
    @PutMapping("/{id}")
    @RequiresPermission("category:update")
    @OperationLog(module = "TAX", operation = "CATEGORY_UPDATE",
            targetType = "CATEGORY", targetId = "#id")
    public ApiResponse<CategoryView> update(@PathVariable("id") long id,
                                            @RequestBody CategoryUpdateRequest request) {
        return ApiResponse.ok(taxonomyService.updateCategory(id, request));
    }

    /** #38 启停分类。 */
    @PutMapping("/{id}/status")
    @RequiresPermission("category:update")
    @OperationLog(module = "TAX", operation = "CATEGORY_STATUS",
            targetType = "CATEGORY", targetId = "#id")
    public ApiResponse<CategoryView> updateStatus(@PathVariable("id") long id,
                                                  @RequestBody com.cmsteamwork.cms.taxonomy.dto.CategoryStatusRequest request) {
        return ApiResponse.ok(taxonomyService.updateCategoryStatus(id, request.status()));
    }

    /** #23 删除分类（逻辑删除）。 */
    @DeleteMapping("/{id}")
    @RequiresPermission("category:delete")
    @OperationLog(module = "TAX", operation = "CATEGORY_DELETE",
            targetType = "CATEGORY", targetId = "#id")
    public ApiResponse<Void> delete(@PathVariable("id") long id) {
        taxonomyService.deleteCategory(id);
        return ApiResponse.ok();
    }
}
