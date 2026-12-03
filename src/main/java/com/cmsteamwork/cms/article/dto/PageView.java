package com.cmsteamwork.cms.article.dto;

import java.util.List;

/**
 * 分页响应（api-spec §1.5）：{@code {items, page, page_size, total}}。
 *
 * <p>{@code total} 必须基于归属过滤与筛选之后的结果集（X-ISO-03）——即在同一条 SQL 的
 * WHERE 条件下计数，不是先全量计数再过滤。
 */
public record PageView<T>(List<T> items, int page, int pageSize, long total) {
}
