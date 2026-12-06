package com.cmsteamwork.cms.system.dto;

import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.common.enums.Role;

import java.util.List;

/**
 * #36 角色视图项（api-spec §10.1）。
 *
 * <p>包含：id / code / name / 该角色持有的全部权限点 code 列表。
 * 前端权限矩阵按此渲染。
 */
public record RoleView(
        long id,
        Role code,
        String name,
        List<PermissionCode> permissions
) {
}
