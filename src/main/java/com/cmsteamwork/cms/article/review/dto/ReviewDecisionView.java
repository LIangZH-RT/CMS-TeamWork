package com.cmsteamwork.cms.article.review.dto;

import com.cmsteamwork.cms.common.enums.ArticleStatus;

import java.time.LocalDateTime;

/**
 * #16 审核通过的响应（api-spec §7.3）。
 *
 * <p>两个分支：立即发布 → {@code PUBLISHED} + 本次 {@code published_at}；
 * 预定时间在未来 → {@code SCHEDULED}，{@code published_at} 保持原值（首次发布时为 {@code null}）。
 */
public record ReviewDecisionView(long id,
                                 ArticleStatus status,
                                 LocalDateTime publishedAt,
                                 LocalDateTime scheduledPublishTime) {
}
