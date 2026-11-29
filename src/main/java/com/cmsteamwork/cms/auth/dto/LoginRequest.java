package com.cmsteamwork.cms.auth.dto;

/**
 * 登录请求（api-spec §5.3）。字段名与口径由接口规范固定，不做额外改名。
 *
 * <p>两个字段都不加 Bean Validation 注解：登录的格式错误要返回
 * {@code 400 USERNAME_INVALID} / {@code 400 PASSWORD_INVALID} 这两个<b>具体子码</b>，
 * 而不是通用的 {@code 40000}，所以校验统一放在 {@code CredentialPolicy} 里做。
 */
public record LoginRequest(String username, String password) {
}
