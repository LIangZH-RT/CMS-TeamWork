package com.cmsteamwork.cms.auth.dto;

import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.Role;

import java.time.LocalDateTime;

/**
 * 用户视图（api-spec §4.2 {@code User}）。
 *
 * <p>不返回密码或密码哈希；本期不采集邮箱、手机号、昵称（SRS §4.1.1）。
 * 时间字段由 {@code JacksonConfig} 统一输出成 {@code +08:00}，这里保持 UTC 的 {@link LocalDateTime}。
 * 注册（#2）与登录（#3）的 {@code data} 都用它，字段集合与 #5 的 {@code User} 部分一致。
 */
public record UserView(
        Long id,
        String username,
        Role role,
        String roleName,
        AccountStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
