package com.cmsteamwork.cms.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.Role;

import java.time.LocalDateTime;

/**
 * #33 用户列表视图项（api-spec §9.1）。
 *
 * <p>只包含管理后台展示需要的字段，<b>绝不暴露</b> {@code password_hash}、
 * {@code last_login_at}（本期无此列）等敏感或内部信息。
 *
 * <p><b>为什么是 POJO 不是 record</b>：AdminUserQueryMapper.xml 用手写 resultMap，
 * MyBatis 默认用 setter 赋值，record 没有 setter 会抛
 * {@code ReflectionException: no setter for property 'id'}。
 * 换成 POJO 既不影响 Jackson 输出（@JsonProperty 保留），也能被 MyBatis resultMap 映射。
 */
public class AdminUserView {

    private long id;
    private String username;
    private Role role;

    @JsonProperty("role_name")
    private String roleName;

    private AccountStatus status;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;

    @JsonProperty("updated_at")
    private LocalDateTime updatedAt;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getRoleName() { return roleName; }
    public void setRoleName(String roleName) { this.roleName = roleName; }

    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
