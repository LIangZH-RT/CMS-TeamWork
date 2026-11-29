package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.common.enums.Role;

import java.util.Collections;
import java.util.Set;

/**
 * 本次请求的当前用户（B 负责，architecture.md §5.1“会话里存什么”条、§5.2 第 3 条）。
 *
 * <p>这个对象<b>不是</b>会话里那份数据：会话里只有 {@code LOGIN_USER_ID}、{@code LOGIN_AT}
 * 与 {@code CSRF_TOKEN}。角色、状态和权限集都是<b>每次请求</b>按 {@code user_id} 从库里重新查出来的
 * （BR-RBAC-005）。因此：
 * <ul>
 *   <li>G 的 #34 停用账号、#35 改角色，在对方<b>下一次请求</b>就生效，不需要去销毁对方会话；</li>
 *   <li>权限集不缓存进会话，也就不存在“改了数据库但会话里还是旧权限”的窗口。</li>
 * </ul>
 *
 * <p>刻意<b>不含登录名，也不含口令哈希</b>：认证只需要“是谁、什么角色、能不能进”；
 * 需要登录名的地方（#5 当前用户、操作日志）各自按需再查，不把无关字段挂在这个高频对象上。
 * 与 {@link UserAuthRow} 配合后，认证链路上根本不读取 {@code password_hash} 这一列。
 *
 * <p>{@link #loadedPermissions()} 采用请求内惰性加载：一次请求里权限切面、归属 scope 可能都要判权限，
 * 但只查一次库（N+1 落点）。这是“每请求从库加载”的实现，不是跨请求缓存。
 */
public final class CurrentUser {

    private final long userId;
    private final int roleId;
    private final Role role;
    private final String roleName;
    private final AccountStatus status;

    private Set<PermissionCode> permissions;
    private boolean permissionsLoaded;

    public CurrentUser(long userId, int roleId, Role role, String roleName, AccountStatus status) {
        this.userId = userId;
        this.roleId = roleId;
        this.role = role;
        this.roleName = roleName;
        this.status = status;
    }

    public long userId() {
        return userId;
    }

    public int roleId() {
        return roleId;
    }

    public Role role() {
        return role;
    }

    public String roleName() {
        return roleName;
    }

    public AccountStatus status() {
        return status;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /** 已加载的权限集；未加载时返回空集合，加载入口只有 {@code PermissionService}。 */
    public Set<PermissionCode> loadedPermissions() {
        return permissions == null ? Collections.emptySet() : permissions;
    }

    public boolean permissionsLoaded() {
        return permissionsLoaded;
    }

    /** 仅供 {@code PermissionService} 在本次请求内回填，不跨请求复用。 */
    public void cachePermissions(Set<PermissionCode> loaded) {
        this.permissions = Set.copyOf(loaded);
        this.permissionsLoaded = true;
    }
}
