package com.cmsteamwork.cms.article.dto;

/**
 * 用户摘要 {@code {id, username}}（api-spec §4.3）。
 *
 * <p>只带这两个字段：文章接口不输出角色、状态、口令哈希等账号信息（SRS §8.2 公开白名单同理）。
 */
public record UserBriefView(Long id, String username) {
}
