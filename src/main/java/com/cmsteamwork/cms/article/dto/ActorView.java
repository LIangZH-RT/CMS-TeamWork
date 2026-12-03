package com.cmsteamwork.cms.article.dto;

/**
 * 操作人（api-spec §4.4）：用户主体带账号，系统主体两项都为 {@code null}。
 *
 * <p>与 BR-AUDIT-004 一致——两类主体不可互换，也不能只存其一。
 */
public record ActorView(String type, Long id, String username) {
}
