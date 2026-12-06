package com.cmsteamwork.cms.system.mapper;

import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.Role;
import com.cmsteamwork.cms.security.ArticleScopeExempt;
import com.cmsteamwork.cms.system.dto.AdminUserView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 管理后台用户列表查询（归属 G，只读查询）。
 *
 * <p>只读：用户启停、角色分配走 B 的 {@code UserMapper#updateById}，本 Mapper 不提供写方法。
 * 列表查询必须能同时满足：keyword（用户名模糊）、role、status、sort（按 created_at / updated_at）。
 *
 * <p>分页由 Service 层用 {@code LIMIT / OFFSET} 控制（参数已做白名单校验，防止 SQL 注入）。
 * 总计数在 Service 层单独查，不和列表合成一条 SQL（避免 COUNT 带 ORDER BY 的额外开销）。
 */
@Mapper
public interface AdminUserQueryMapper {

    /**
     * 按条件查用户列表（带分页 + 排序）。
     *
     * @param keyword   用户名模糊匹配（{@code %keyword%}），null / 空 = 不筛
     * @param role      角色代码（EDITOR / ADMIN），null = 不筛
     * @param status    账号状态（ENABLED / DISABLED），null = 不筛
     * @param orderBy   排序列（白名单：created_at / updated_at）
     * @param orderDir  ASC / DESC
     * @param offset    偏移量
     * @param limit     每页大小
     */
    List<AdminUserView> selectUserList(@Param("keyword") String keyword,
                                       @Param("role") Role role,
                                       @Param("status") AccountStatus status,
                                       @Param("orderBy") String orderBy,
                                       @Param("orderDir") String orderDir,
                                       @Param("offset") int offset,
                                       @Param("limit") int limit);

    /** 同条件总计数（供分页 header 用）。 */
    long countUsers(@Param("keyword") String keyword,
                    @Param("role") Role role,
                    @Param("status") AccountStatus status);

    /** 检查是否还有其他启用的管理员（启停或降为编辑时调用，防最后一个管理员被改走 BR-USER-003）。 */
    int countOtherEnabledAdmins(@Param("excludeId") long excludeId);

    /** 检查某编辑名下是否有文章（提升为管理员前调用，BR-ROLE-003）。
     *  豁免归属闸：管理员需要查<b>任意</b>作者名下的文章数，安全边界在 Service 层（只有 ADMIN 角色会走到这里）。 */
    @ArticleScopeExempt
    int countArticlesByAuthor(@Param("authorId") long authorId);
}
