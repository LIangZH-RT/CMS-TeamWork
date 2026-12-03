package com.cmsteamwork.cms.article.dto;

/** 标签摘要：文章详情 / 列表里的 {@code tags[]}；无标签时返回空集合（api-spec §1.2）。 */
public record TagBriefView(Long id, String name) {
}
