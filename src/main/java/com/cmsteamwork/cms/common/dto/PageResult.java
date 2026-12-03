package com.cmsteamwork.cms.common.dto;

import java.util.List;

/**
 * 分页响应（<b>归属 H</b> 的公共分页对象口径，api-spec §1.5）：
 * {@code {items, page, page_size, total}}。
 *
 * <p>放在 {@code common/} 是 team-division.md §3.5 第 4 条的要求：共享的分页、响应体由 H 维护，
 * 各业务包不得在自包里另立同名对象。#14 审核队列与后续所有分页接口共用本类。
 *
 * <p>注：H 的正式版本若增加字段，以 H 的版本为准；JSON 形状不变，调用方无需改动。
 */
public record PageResult<T>(List<T> items, int page, int pageSize, long total) {
}
