package com.cmsteamwork.cms.system;

import com.cmsteamwork.cms.auth.entity.RoleEntity;
import com.cmsteamwork.cms.auth.mapper.RoleMapper;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.common.enums.Role;
import com.cmsteamwork.cms.security.mapper.PermissionMapper;
import com.cmsteamwork.cms.system.dto.PermissionView;
import com.cmsteamwork.cms.system.dto.RoleView;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 角色与权限点只读查询（#36 / #37，归属 G）。
 *
 * <p>role 和 permission 两张表都是运行时只读（V1 迁移写种子，决策 D5），
 * 所以本类<b>不提供任何写方法</b>。前端角色权限矩阵按两个接口拼装。
 *
 * <p>角色持有的权限点通过 {@link PermissionMapper#selectCodesByRoleId} 查，
 * 一条 JOIN 拿到完整权限集，避免逐个权限点查（schema.md §4.0）。
 */
@Service
public class RolePermissionQueryService {

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;

    public RolePermissionQueryService(RoleMapper roleMapper,
                                      PermissionMapper permissionMapper) {
        this.roleMapper = roleMapper;
        this.permissionMapper = permissionMapper;
    }

    /**
     * #36 角色列表（含每个角色的权限点列表）。
     */
    public List<RoleView> listRoles() {
        List<RoleEntity> roles = roleMapper.selectList(null);
        List<RoleView> result = new ArrayList<>();
        for (RoleEntity role : roles) {
            List<PermissionCode> permissions = permissionMapper.selectCodesByRoleId(role.getId());
            result.add(new RoleView(
                    role.getId().longValue(),
                    role.getCode(),
                    role.getName(),
                    permissions));
        }
        return result;
    }

    /**
     * #37 权限点全清单（供管理后台展示"所有权限点"列）。
     *
     * <p>直接返回 {@link PermissionCode} 枚举的全部值——权限点种子随 V1 迁移写入，
     * 枚举是数据库的镜像（两者必须一致，启动检查会验证）。
     */
    public List<PermissionView> listAllPermissions() {
        List<PermissionView> result = new ArrayList<>();
        for (PermissionCode code : PermissionCode.values()) {
            result.add(PermissionView.from(code));
        }
        return result;
    }
}
