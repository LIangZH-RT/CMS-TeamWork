package com.cmsteamwork.cms.security.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.security.entity.PermissionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 权限点 Mapper（<b>表所有者 B</b>，schema.md §4.0 权限集查询条）。
 *
 * <p>{@link #selectCodesByUserId} 是全项目唯一的“取权限集”SQL：一条 JOIN 拿到该账号角色持有的
 * 全部权限点，**不逐个权限点查**（schema.md §4.0 明确标注这是 N+1 落点）。
 * 它每个请求最多执行一次，结果只放进本次请求的 {@code CurrentUser}（BR-RBAC-005）。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<PermissionEntity> {

    @Select("""
            SELECT p.code
              FROM `user` u
              JOIN role_permission rp ON rp.role_id = u.role_id
              JOIN permission p       ON p.id = rp.permission_id
             WHERE u.id = #{userId}
            """)
    List<String> selectCodesByUserId(@Param("userId") long userId);

    /** 供调试与启动自检使用：某个角色持有的权限点。 */
    @Select("""
            SELECT p.code
              FROM role_permission rp
              JOIN permission p ON p.id = rp.permission_id
             WHERE rp.role_id = #{roleId}
            """)
    List<PermissionCode> selectCodesByRoleId(@Param("roleId") int roleId);
}
