package com.cmsteamwork.cms.article.dto;

import java.util.Map;

/**
 * 按状态计数（api-spec §6.9 #32）。
 *
 * <p>{@code by_status} 固定 6 个键、值不小于 0；没有文章的状态为 0，不省略键——
 * 前端直接渲染六个标签页，不需要再判空（X-ISO-04）。
 *
 * <p>{@code total} 是 6 项之和，且基于<b>该次请求的筛选条件</b>：
 * 同一组参数传给 #6 与 #32 时，#32 的 {@code total} 必须等于 #6 不带 {@code status} 时的 {@code total}
 * （X-ISO-03）。
 */
public record ArticleCountsView(Map<String, Long> byStatus, long total) {
}
