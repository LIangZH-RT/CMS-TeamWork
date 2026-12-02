package com.cmsteamwork.cms.article.review.dto;

/**
 * 队列项里的分类摘要（api-spec §4.7 {@code CategoryBrief}）。
 */
public record ReviewCategory(long id, String name) {
}
