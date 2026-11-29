package com.cmsteamwork.cms.security;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.security.mapper.PermissionMapper;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 权限集加载与判定（B 负责，SRS BR-RBAC-005、architecture.md §5.2 第 3 条）。
 *
 * <p><b>权限集每请求从库加载，不缓存进会话。</b>理由：#35 分配角色、#34 停用账号之后，
 * 被操作账号必须在下一次请求就按新角色判定（BR-RBAC-005）。如果权限集存在会话里，
 * 改完角色要等对方重新登录才生效，而“会话何时结束”是不可控的。
 *
 * <p>性能上用“一次请求只查一次库”折中：{@link CurrentUser} 里带一个请求内的惰性缓存，
 * 权限切面、归属 scope 在同一个请求里判多次也只查一次（一条 JOIN SQL，不是逐个权限点查——N+1 落点）。
 * 这个缓存的生命周期是<b>一次请求</b>，不是一次会话。
 *
 * <p><b>本类是全代码库唯一读取权限集并做比较的地方</b>（arch §5.2 结构保证 1）。
 * Service 里不出现角色 / 权限判断，源码扫描测试将来断言 {@code hasPermission} 只在这里被调用。
 */
@Service
public class PermissionService {

    private final PermissionMapper permissionMapper;

    public PermissionService(PermissionMapper permissionMapper) {
        this.permissionMapper = permissionMapper;
    }

    /** 按当前用户角色取权限点集合（请求内只查一次）。 */
    public Set<PermissionCode> permissionCodes(CurrentUser currentUser) {
        if (currentUser.permissionsLoaded()) {
            return currentUser.loadedPermissions();
        }
        List<String> codes = permissionMapper.selectCodesByUserId(currentUser.userId());
        Set<PermissionCode> permissions = new LinkedHashSet<>(codes.size());
        for (String code : codes) {
            permissions.add(PermissionCode.from(code));
        }
        currentUser.cachePermissions(permissions);
        return currentUser.loadedPermissions();
    }

    /**
     * 权限闸的实际判定。全代码库只有 {@link PermissionAspect} 调用它。
     */
    public boolean hasPermission(CurrentUser currentUser, PermissionCode required) {
        return permissionCodes(currentUser).contains(required);
    }
}
