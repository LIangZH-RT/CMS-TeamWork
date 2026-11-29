package com.cmsteamwork.cms.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.Role;

import java.time.LocalDateTime;

/**
 * 角色实体（<b>表所有者 B</b>，schema.md §4.0）。
 *
 * <p>本期内置 {@code EDITOR} / {@code ADMIN} 两行，只由迁移 V1 写入；
 * 应用账号对 {@code role} 只有 {@code SELECT}（BR-RBAC-002），所以这里<b>不会有</b>写方法。
 */
@TableName("role")
public class RoleEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 列 {@code code} 直接映射枚举，库里与接口同一套英文代码。 */
    private Role code;

    private String name;

    private LocalDateTime createdAt;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Role getCode() {
        return code;
    }

    public void setCode(Role code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
