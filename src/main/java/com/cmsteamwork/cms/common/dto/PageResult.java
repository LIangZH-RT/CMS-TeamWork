package com.cmsteamwork.cms.common.dto;

import java.util.List;

/**
 * 分页响应（api-spec §1.5）：{@code {items, page, page_size, total}}。
 *
 * <p><b>归属 H 的公共模型</b>：所有分页接口共用一份（#6 列表、#21 审核队列、#32 统计）。
 * 本类由 C 在 #22 评审后从 {@code article/dto} 挪到 {@code common/dto}，JSON 形状不变；
 * H 若提供同口径实现，直接替换本类即可，字段名与顺序保持一致。
 *
 * <p>{@code total} 必须基于归属过滤与筛选之后的结果集（X-ISO-03）——即在同一条 SQL 的
 * WHERE 条件下计数，不是先全量计数再过滤。
 */
public record PageResult<T>(List<T> items, int page, int pageSize, long total) {
}
