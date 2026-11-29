package com.cmsteamwork.cms.auth.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.AccountStatus;

import java.time.LocalDateTime;

/**
 * 账号实体（<b>表所有者 B</b>，schema.md §4.1、SRS §4.1.1）。
 *
 * <p>三个容易写错的地方：
 * <ul>
 *   <li>表名 {@code user} 是 MySQL 保留字，必须加反引号；</li>
 *   <li>{@code username} <b>只存规范形式</b>（去首尾空白后转小写），规范化在
 *       {@code CredentialPolicy} 里做，库里不存原始输入；</li>
 *   <li>没有 {@code deleted} 列：账号不可删除（BR-USER-002），只能停用。
 *       <b>不要</b>给本类加 {@code @TableLogic}。</li>
 * </ul>
 */
@TableName("`user`")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    @TableField("password_hash")
    private String passwordHash;

    @TableField("role_id")
    private Integer roleId;

    private AccountStatus status;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Integer getRoleId() {
        return roleId;
    }

    public void setRoleId(Integer roleId) {
        this.roleId = roleId;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
