package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;

/**
 * 列表行的「最近一次驳回或下架」（api-spec §4.11 的 LatestEvent）。
 *
 * <p>语义固定（SRS §7.2（3））：
 * <ul>
 *   <li>只取「驳回」「下架」两类留痕，<b>跨类型</b>按操作时间取最新一条；</li>
 *   <li>文章后续重新提交、审核通过、再次发布<b>都不清除</b>该值；</li>
 *   <li>从未发生时为 {@code null}，不得显示占位文案。</li>
 * </ul>
 * {@code rejectCategory} 只有 {@code REJECT} 有值；{@code reason} 对两类都有值。
 */
public record LatestEventView(String type, LocalDateTime operatedAt, ActorView operator,
                              String rejectCategory, String reason) {
}
