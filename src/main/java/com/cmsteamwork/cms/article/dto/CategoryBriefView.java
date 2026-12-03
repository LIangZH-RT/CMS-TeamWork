package com.cmsteamwork.cms.article.dto;

/** 分类摘要：文章详情 / 列表里的 {@code category}（api-spec §4.7 的 TaxonomyBrief）。 */
public record CategoryBriefView(Long id, String name) {
}
