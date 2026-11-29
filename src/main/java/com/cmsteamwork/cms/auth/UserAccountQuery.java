package com.cmsteamwork.cms.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cmsteamwork.cms.auth.entity.RoleEntity;
import com.cmsteamwork.cms.auth.entity.User;
import com.cmsteamwork.cms.auth.mapper.RoleMapper;
import com.cmsteamwork.cms.auth.mapper.UserMapper;
import org.springframework.stereotype.Component;

/**
 * 账号的只读查询（B 负责，architecture.md §5.1 登录拦截条）。
 *
 * <p>为什么单独抽出来：认证拦截器<b>每个请求</b>都要按 {@code user_id} 查一次账号状态与角色，
 * 这么频繁的查询如果散落在拦截器与 Service 里各写一份，两边的判定口径就会慢慢分叉
 * （例如一边判 {@code DISABLED}、另一边忘了判）。
 *
 * <p>查询按用途分列，见 {@link UserMapper} 的类注释：认证只取 {@code id / role_id / status}，
 * 个人资料不取 {@code password_hash}。认证链路上没有任何一处需要口令哈希。
 *
 * <p>这里<b>不缓存</b>：停用账号、改角色必须在被操作账号的下一次请求生效（BR-USER-001、BR-RBAC-005）。
 */
@Component
public class UserAccountQuery {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    public UserAccountQuery(UserMapper userMapper, RoleMapper roleMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
    }

    /** 按规范化登录名查账号；不存在返回 {@code null}。仅登录校验使用（需要口令哈希）。 */
    public User findByNormalizedUsername(String normalizedUsername) {
        return userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getUsername, normalizedUsername));
    }

    /** 个人资料：#5 当前用户使用，不含口令哈希。 */
    public User findProfileById(long userId) {
        return userMapper.selectProfileById(userId);
    }

    public RoleEntity findRole(int roleId) {
        return roleMapper.selectById(roleId);
    }

    /**
     * 组装本次请求的 {@link CurrentUser}。账号不存在或角色行缺失都返回 {@code null}，
     * 由调用方按“未认证”处理——不区分“不存在”与“已停用”，避免泄露账号状态。
     *
     * <p>只查 {@code id / role_id / status} 三列；角色名从 {@code role} 表取（很小、且不含敏感列）。
     */
    public CurrentUser loadCurrentUser(long userId) {
        UserAuthRow row = userMapper.selectAuthRow(userId);
        if (row == null || row.getRoleId() == null) {
            return null;
        }
        RoleEntity role = roleMapper.selectById(row.getRoleId());
        if (role == null) {
            return null;
        }
        return new CurrentUser(
                row.getId(),
                row.getRoleId(),
                role.getCode(),
                role.getName(),
                row.getStatus());
    }
}
