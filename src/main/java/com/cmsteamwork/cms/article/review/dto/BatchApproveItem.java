package com.cmsteamwork.cms.article.review.dto;

/**
 * #40 批量审核通过的单条（api-spec §7.6）。
 *
 * <p>每条都必须带 {@code submission_id}：轮次保护不因批量而放宽（BR-BATCH-005）。
 */
public record BatchApproveItem(Long articleId, Long submissionId) {
}
