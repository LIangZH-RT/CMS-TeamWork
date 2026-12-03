package com.cmsteamwork.cms.taxonomy.dto;

import java.util.List;

/**
 * 分页响应体（api-spec §1.5）：{@code {items, page, page_size, total}}。
 *
 * <p>【临时】分页对象归 H 的 {@code common/} 维护；H 的 PR 合并后改用 H 的版本，
 * 本类随即删除（与 {@code ErrorCode}、{@code CategoryStatus} 的过渡方式一致）。
 */
public record PageResult<T>(List<T> items, int page, int pageSize, long total) {
}
