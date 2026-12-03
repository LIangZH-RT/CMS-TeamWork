package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;

/**
 * 最近一次驳回（api-spec §4.10）：文章详情专用。
 *
 * <p>与列表的 {@code latest_event} 不同：详情<b>按类型分别</b>返回最近一次驳回与最近一次下架，
 * 不做跨类型比较（SRS §7.2（3））。从未驳回时为 {@code null}。
 */
public record LatestRejectionView(String rejectCategory, String comment,
                                  ActorView operator, LocalDateTime operatedAt) {
}
