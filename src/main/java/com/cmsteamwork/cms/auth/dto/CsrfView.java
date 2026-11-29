package com.cmsteamwork.cms.auth.dto;

/**
 * CSRF 令牌响应（api-spec §5.1 {@code GET /api/auth/csrf}）。
 *
 * <p>{@code header_name} 一起下发，前端不必把请求头名硬编码在代码里（Axios 统一实例使用它）。
 * 令牌只存在于响应体和会话中，<b>不</b>下发 {@code XSRF-TOKEN} Cookie（api-spec §2.2）。
 */
public record CsrfView(String headerName, String token) {
}
