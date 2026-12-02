package com.cmsteamwork.cms.article.review.dto;

/**
 * #16 审核通过请求体（api-spec §7.3）。
 *
 * <p><b>只有这一个字段</b>：管理员实际查看的提交轮次标识。审核接口不接受任何内容字段，
 * 也不接受「发布」动作参数——不是靠校验拒绝，而是 DTO 里根本不存在（INV-03、BR-007）。
 * 请求体带其它字段时由 Jackson 的 {@code FAIL_ON_UNKNOWN_PROPERTIES} 转成 400 FIELD_NOT_WRITABLE。
 */
public record ApproveRequest(Long submissionId) {
}
