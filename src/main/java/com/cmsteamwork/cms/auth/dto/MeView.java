package com.cmsteamwork.cms.auth.dto;

import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.Role;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 当前用户（api-spec §5.5 {@code GET /api/auth/me}）。
 *
 * <p>比 {@link UserView} 多一个 {@code permissions}：前端据此显示菜单与按钮（FR-AUTH-005）。
 * <b>这只是展示依据</b>——前端路由守卫不承担任何权限职责，授权仍由服务端权限闸判定。
 *
 * <p>{@code permissions} 按代码升序排列（api-spec §4.2 附注），每次请求从库加载（BR-RBAC-005）。
 */
public record MeView(
        Long id,
        String username,
        Role role,
        String roleName,
        AccountStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<String> permissions) {
}
