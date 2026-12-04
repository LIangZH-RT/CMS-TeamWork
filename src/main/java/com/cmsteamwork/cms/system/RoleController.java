package com.cmsteamwork.cms.system;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.security.RequiresPermission;
import com.cmsteamwork.cms.system.dto.PermissionView;
import com.cmsteamwork.cms.system.dto.RoleView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色与权限点只读接口 #36 / #37（归属 G，api-spec §10）。
 *
 * <p>role 和 permission 运行时只读（决策 D5，V1 迁移写种子），
 * 所以这里只有 GET，没有任何写方法。两个端点的权限点都是 {@code role:read}，
 * 只有 ADMIN 拥有（V1 角色-权限种子）。
 *
 * <p>Service 层是 {@link RolePermissionQueryService}——不依赖 B 的写操作。
 */
@RestController
public class RoleController {

    private final RolePermissionQueryService queryService;

    public RoleController(RolePermissionQueryService queryService) {
        this.queryService = queryService;
    }

    /**
     * #36 角色列表（含每个角色的权限点列表）。
     * 前端角色权限矩阵的行数据。
     */
    @GetMapping("/api/roles")
    @RequiresPermission("role:read")
    public ApiResponse<List<RoleView>> listRoles() {
        return ApiResponse.ok(queryService.listRoles());
    }

    /**
     * #37 权限点全清单。前端角色权限矩阵的列数据。
     */
    @GetMapping("/api/permissions")
    @RequiresPermission("role:read")
    public ApiResponse<List<PermissionView>> listAllPermissions() {
        return ApiResponse.ok(queryService.listAllPermissions());
    }
}
