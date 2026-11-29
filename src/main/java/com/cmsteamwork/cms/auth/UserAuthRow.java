package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.enums.AccountStatus;

/**
 * 认证专用投影（B 负责，architecture.md §5.1“每请求查状态与角色”条）。
 *
 * <p>只承载认证判定真正需要的三列：{@code id}、{@code role_id}、{@code status}。
 *
 * <p>为什么不直接用 {@code User} 实体：实体映射了 {@code password_hash}，
 * 用 {@code selectById} 会把口令哈希带进每个请求的内存与（DEBUG 级别下的）SQL 日志里。
 * 认证路径没有任何地方需要它，多读一列只是多一个泄露面。
 */
public class UserAuthRow {

    private Long id;
    private Integer roleId;
    private AccountStatus status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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
}
