package com.cmsteamwork.cms.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.auth.UserAuthRow;
import com.cmsteamwork.cms.auth.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 账号 Mapper（<b>表所有者 B</b>）。
 *
 * <p>写操作只有 {@code SELECT / INSERT / UPDATE}：账号不可删除（BR-USER-002）。
 * 注意这条约束在「单账号开发库」模型下<b>不再由数据库权限兜底</b>，
 * 由 Service 层与本接口不提供删除方法来保证（见 runbook 的偏离说明）。
 *
 * <p>三处查询按“用到哪些列就只查哪些列”拆分，避免把 {@code password_hash}
 * 带进不需要它的路径（认证拦截器每请求都会查一次，最容易把哈希写进 SQL 日志）：
 * <ul>
 *   <li>{@link #selectAuthRow}：认证判定，只要 {@code id / role_id / status}；</li>
 *   <li>{@link #selectProfileById}：#5 当前用户，要登录名与时间，但不要哈希；</li>
 *   <li>{@code selectOne}（MyBatis-Plus 生成）：登录校验，这里才需要哈希。</li>
 * </ul>
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {

    /** 认证专用：只取三列，不读 {@code password_hash}。 */
    @Select("SELECT id, role_id, status FROM `user` WHERE id = #{userId}")
    UserAuthRow selectAuthRow(@Param("userId") long userId);

    /** 个人资料视图：不含 {@code password_hash}。 */
    @Select("""
            SELECT id, username, role_id, status, created_at, updated_at
              FROM `user`
             WHERE id = #{userId}
            """)
    User selectProfileById(@Param("userId") long userId);
}
