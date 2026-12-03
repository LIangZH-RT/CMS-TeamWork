package com.cmsteamwork.cms.taxonomy.dto;

/** #22 修改分类请求体（api-spec §9.3）：名称与父分类可一起改。 */
public record CategoryUpdateRequest(String name, Long parentId) {
}
