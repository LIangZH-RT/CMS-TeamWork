package com.cmsteamwork.cms.auth.dto;

/**
 * 注册请求（api-spec §5.2）。
 *
 * <p>请求体里<b>没有</b> {@code role} 字段：注册只能创建 {@code EDITOR}（FR-USER-001、SRS §4.1.1）。
 * 有人显式传 {@code "role": "ADMIN"} 时，Jackson 的未知字段检测会把它变成
 * {@code 400 FIELD_NOT_WRITABLE}，而不是“忽略这个字段然后照常注册”。
 */
public record RegisterRequest(String username, String password) {
}
