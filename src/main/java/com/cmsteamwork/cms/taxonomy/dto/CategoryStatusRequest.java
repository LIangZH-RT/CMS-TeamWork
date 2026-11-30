package com.cmsteamwork.cms.taxonomy.dto;

import com.cmsteamwork.cms.common.enums.CategoryStatus;

/** #38 分类启停请求体（api-spec §9.4.1）：{@code {"status": "DISABLED"}}。 */
public record CategoryStatusRequest(CategoryStatus status) {
}
