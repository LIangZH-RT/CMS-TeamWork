package com.cmsteamwork.cms.system;

import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.auth.entity.RoleEntity;
import com.cmsteamwork.cms.auth.entity.User;
import com.cmsteamwork.cms.auth.mapper.RoleMapper;
import com.cmsteamwork.cms.auth.mapper.UserMapper;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.Role;
import com.cmsteamwork.cms.system.dto.AdminUserView;
import com.cmsteamwork.cms.system.mapper.AdminUserQueryMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * 用户管理（#33/#34/#35，归属 G）。
 *
 * <p>与 B 的接口约定（见 {@code system/package-info.java}）：
 * 改 {@code user.status} / {@code user.role_id} 通过 B 的 {@link UserMapper}（BaseMapper#updateById），
 * 不自建写 Mapper。写操作加 {@code @Transactional}（architecture.md §5.7）。
 *
 * <p>三条不可让步的业务校验（SRS / BR）：
 * <ul>
 *   <li>启停 / 降角色时：必须保留至少一个启用的管理员（BR-USER-003、40909）；</li>
 *   <li>提升为管理员时：编辑名下不能有文章（BR-ROLE-003、40910）——管理员不写文章（BR-ROLE-002）；</li>
 *   <li>排序字段：只允许 {@code created_at / username} 两个（防 SQL 注入）。</li>
 * </ul>
 *
 * <p>本类<b>不判权限</b>（切面判）；但会拒绝<b>操作自己</b>（api-spec §5.7 / §5.8：
 * {@code 409 LAST_ADMIN} 覆盖「操作自己」）。理由不是权限，而是可恢复性：管理员停用或降级自己后
 * 无法再用本接口改回来，只能靠另一个管理员介入；把它挡在入口比事后解释简单。
 * 与「至少保留一个启用管理员」合并后，单管理员系统里任何自伤路径都返回同一个 40909。
 */
@Service
public class UserManagementService {

    /** 允许的排序列（白名单）。 */
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("created_at", "username");

    private final AdminUserQueryMapper queryMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    public UserManagementService(AdminUserQueryMapper queryMapper,
                                 UserMapper userMapper,
                                 RoleMapper roleMapper) {
        this.queryMapper = queryMapper;
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
    }

    // ============================================================================
    //  #33 GET /api/admin/users 用户列表
    // ============================================================================

    /**
     * 用户列表（后台管理）。
     *
     * <p>排序参数按 api-spec §5.6 与 §5.8 的统一形态取 {@code sort=字段,方向}（默认 {@code created_at,desc}），
     * 与标签列表的 {@code sort=name,asc} 同形，不另设 {@code order} 参数。
     * 字段白名单 {@code created_at / username}；字段或方向不合法一律返回 40018。
     * keyword / role / status 为 null / 空时不筛选。
     *
     * @param rawSort {@code 字段,方向}；为空时取默认值
     */
    public PageResult<AdminUserView> listUsers(String keyword, Role role, AccountStatus status,
                                               String rawSort,
                                               int page, int pageSize) {
        String[] order = parseSort(rawSort);
        String safeOrderBy = order[0];
        String safeOrderDir = order[1];
        int safePage = Math.max(1, page);
        int safePageSize = Math.min(100, Math.max(1, pageSize));

        int offset = (safePage - 1) * safePageSize;
        AccountStatus statusFilter = status;

        String kw = keyword != null && !keyword.isBlank() ? keyword.trim() : null;
        List<AdminUserView> items = queryMapper.selectUserList(
                kw, role, statusFilter, safeOrderBy, safeOrderDir, offset, safePageSize);
        long total = queryMapper.countUsers(kw, role, statusFilter);

        return new PageResult<>(items, safePage, safePageSize, total);
    }

    // ============================================================================
    //  #34 PUT /api/admin/users/{id}/status 启停账号
    // ============================================================================

    /**
     * 启停账号。
     *
     * <p>从启用→停用时：必须保留至少一个其他启用的管理员（BR-USER-003）。
     * 管理员→停用 触发；编辑→停用 不触发（编辑停用不影响管理员角色数量）。
     */
    @Transactional
    public void updateStatus(long userId, AccountStatus newStatus) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        requireNotSelf(userId);

        // 只校验「启用→停用」且目标是管理员的场景
        if (newStatus == AccountStatus.DISABLED) {
            RoleEntity role = roleMapper.selectById(user.getRoleId());
            if (role != null && Role.ADMIN.code().equals(role.getCode())) {
                int remaining = queryMapper.countOtherEnabledAdmins(userId);
                if (remaining == 0) {
                    throw new ApiException(ErrorCode.LAST_ADMIN);
                }
            }
        }

        user.setStatus(newStatus);
        userMapper.updateById(user);
    }

    // ============================================================================
    //  #35 PUT /api/admin/users/{id}/role 分配角色
    // ============================================================================

    /**
     * 分配角色。
     *
     * <p>三条业务校验（SRS §4.5 权限矩阵 + BR-ROLE-002/003）：
     * <ol>
     *   <li>目标角色必须在 role 表里存在（由 Role 枚举 + ck_role_code CHECK 约束兜底）；</li>
     *   <li>从 ADMIN 降为 EDITOR 时：必须保留至少一个其他启用的管理员（40909）；</li>
     *   <li>从 EDITOR 升为 ADMIN 时：该编辑名下不能有文章（40910）。</li>
     * </ol>
     */
    @Transactional
    public void assignRole(long userId, Role targetRole) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        requireNotSelf(userId);

        RoleEntity targetRoleEntity = roleMapper.selectOne(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<RoleEntity>lambdaQuery()
                        .eq(RoleEntity::getCode, targetRole));
        if (targetRoleEntity == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "目标角色不存在");
        }

        RoleEntity currentRole = roleMapper.selectById(user.getRoleId());

        // 3. 提升编辑为管理员：名下不能有文章（BR-ROLE-003）
        if (targetRole == Role.ADMIN && currentRole != null && Role.EDITOR.code().equals(currentRole.getCode())) {
            int articleCount = queryMapper.countArticlesByAuthor(userId);
            if (articleCount > 0) {
                throw new ApiException(ErrorCode.ROLE_CHANGE_FORBIDDEN);
            }
        }

        // 2. 管理员降为编辑：必须保留至少一个其他启用的管理员（BR-USER-003）
        if (targetRole == Role.EDITOR && currentRole != null && Role.ADMIN.code().equals(currentRole.getCode())) {
            AccountStatus currentStatus = user.getStatus();
            // 只有当前账号是启用状态的管理员时才需要检查
            if (currentStatus == AccountStatus.ENABLED) {
                int remaining = queryMapper.countOtherEnabledAdmins(userId);
                if (remaining == 0) {
                    throw new ApiException(ErrorCode.LAST_ADMIN);
                }
            }
        }

        user.setRoleId(targetRoleEntity.getId());
        userMapper.updateById(user);
    }

    // ============================================================================
    //  公共方法
    // ============================================================================

    /**
     * 拒绝操作自己（api-spec §5.7 / §5.8：{@code 409 LAST_ADMIN} 覆盖「操作自己」）。
     *
     * <p>注意判定位置：在 404 之后、业务校验之前。所以「编辑调用 #34 改自己」仍是 404
     * （编辑器没有 {@code user:status}，权限闸已经把它挡在方法外），只有<strong>管理员</strong>
     * 走到这里才会得到 40909——不会因为这条检查泄露某账号是否管理员。
     */
    private void requireNotSelf(long targetUserId) {
        long currentUserId = CurrentUserHolder.require().userId();
        if (currentUserId == targetUserId) {
            throw new ApiException(ErrorCode.LAST_ADMIN);
        }
    }

    /**
     * 解析 {@code sort=字段,方向}，默认 {@code created_at,desc}；字段白名单与方向不合法 → 40018。
     *
     * @return {@code [列名, ASC|DESC]}
     */
    private String[] parseSort(String rawSort) {
        String sort = rawSort == null || rawSort.isBlank() ? "created_at,desc" : rawSort.strip();
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
        }
        String field = parts[0].strip().toLowerCase();
        String direction = parts[1].strip().toLowerCase();
        if (!ALLOWED_SORT_FIELDS.contains(field)
                || (!"asc".equals(direction) && !"desc".equals(direction))) {
            throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
        }
        return new String[]{field, direction.toUpperCase()};
    }
}
