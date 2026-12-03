package com.cmsteamwork.cms.article.review.dto;

/**
 * 队列项里的标签摘要（api-spec §4.7 {@code TagBrief}）。
 */
public record ReviewTag(long id, String name) {
}
