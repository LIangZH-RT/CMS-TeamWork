package com.cmsteamwork.cms.article.review.dto;

/**
 * #17 驳回请求体（api-spec §7.4）。
 *
 * <p>类别、意见均必填；意见为空字符串或纯空格按缺失处理（BR-AUDIT-003）。
 * 同样没有任何内容字段（INV-03）。
 */
public record RejectRequest(Long submissionId, String rejectCategory, String comment) {
}
