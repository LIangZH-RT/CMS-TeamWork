package com.cmsteamwork.cms.taxonomy.dto;

/** #21 创建分类请求体（api-spec §9.2）。{@code parent_id} 可空、{@code sort_order} 默认 0。 */
public record CategoryCreateRequest(String name, Long parentId, Integer sortOrder) {
}
