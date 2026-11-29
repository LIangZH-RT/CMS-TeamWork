package com.cmsteamwork.cms.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.auth.entity.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * 账号 Mapper（<b>表所有者 B</b>）。只有 {@code SELECT / INSERT / UPDATE}：
 * 应用数据库账号对 {@code user} 没有 {@code DELETE}（BR-USER-002、R__app_grants.sql）。
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
