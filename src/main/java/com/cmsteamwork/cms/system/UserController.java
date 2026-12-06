package com.cmsteamwork.cms.system;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.aop.OperationLog;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.Role;
import com.cmsteamwork.cms.security.RequiresPermission;
import com.cmsteamwork.cms.system.dto.AdminUserView;
import com.cmsteamwork.cms.system.dto.UserRoleRequest;
import com.cmsteamwork.cms.system.dto.UserStatusRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理接口 #33/#34/#35（归属 G，api-spec §9）。
 *
 * <p>所有端点都需要 {@code user:*} 权限——只有 ADMIN 有这些权限点（V1 角色-权限种子）。
 * Controller 只做参数接收和包响应，业务逻辑在 {@link UserManagementService}。
 */
@RestController
@RequestMapping("/api/admin/users")
public class UserController {

    private final UserManagementService userManagementService;

    public UserController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    /**
     * #33 用户列表。
     *
     * <p>排序字段白名单校验（Service 里做）：created_at / updated_at / username。
     * 默认按 created_at DESC。
     */
    @GetMapping
    @RequiresPermission("user:read")
    public ApiResponse<PageResult<AdminUserView>> listUsers(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "role", required = false) Role role,
            @RequestParam(name = "status", required = false) AccountStatus status,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "order", required = false) String order,
            @RequestParam(name = "page", required = false, defaultValue = "1") Integer page,
            @RequestParam(name = "page_size", required = false, defaultValue = "20") Integer pageSize) {
        return ApiResponse.ok(userManagementService.listUsers(
                keyword, role, status, sort, order, page, pageSize));
    }

    /**
     * #34 启停账号。
     *
     * <p>只能在 ENABLED ↔ DISABLED 之间切换。Service 负责：
     * 1) 目标账号必须存在；
     * 2) 管理员账号停用时必须保留至少一个其他启用的管理员（BR-USER-003、40909）。
     */
    @PutMapping("/{id}/status")
    @RequiresPermission("user:status")
    @OperationLog(module = "USER", operation = "USER_STATUS",
            targetType = "USER", targetId = "#id")
    public ApiResponse<Void> updateStatus(@PathVariable("id") long id,
                                          @Valid @RequestBody UserStatusRequest request) {
        userManagementService.updateStatus(id, request.status());
        return ApiResponse.ok();
    }

    /**
     * #35 分配角色。
     *
     * <p>只能传 EDITOR / ADMIN。Service 负责：
     * 1) 目标账号必须存在；
     * 2) 管理员降为编辑时必须保留至少一个其他启用的管理员（40909）；
     * 3) 编辑提升为管理员时该编辑名下不能有文章（BR-ROLE-003、40910）。
     */
    @PutMapping("/{id}/role")
    @RequiresPermission("user:assign-role")
    @OperationLog(module = "USER", operation = "USER_ROLE",
            targetType = "USER", targetId = "#id")
    public ApiResponse<Void> assignRole(@PathVariable("id") long id,
                                        @Valid @RequestBody UserRoleRequest request) {
        userManagementService.assignRole(id, request.roleCode());
        return ApiResponse.ok();
    }
}
