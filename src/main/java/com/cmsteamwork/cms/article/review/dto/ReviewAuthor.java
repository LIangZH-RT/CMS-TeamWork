package com.cmsteamwork.cms.article.review.dto;

/**
 * 队列项里的作者摘要（api-spec §4.3 {@code UserBrief}）。
 *
 * <p>只有 {@code id} 与 {@code username}；不返回角色、状态或其他账号信息。
 */
public record ReviewAuthor(long id, String username) {
}
