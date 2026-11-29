package com.cmsteamwork.cms.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.auth.entity.RoleEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色 Mapper（<b>表所有者 B</b>）。{@code role} 运行时只读（BR-RBAC-002）：
 * 应用账号只有 {@code SELECT}，所以这里只用于按代码取角色行（注册时定位 {@code EDITOR}）。
 */
@Mapper
public interface RoleMapper extends BaseMapper<RoleEntity> {
}
