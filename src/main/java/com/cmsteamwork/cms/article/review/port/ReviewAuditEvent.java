package com.cmsteamwork.cms.article.review.port;

import java.time.LocalDateTime;

/**
 * 一条待写入的审核结论留痕（<b>端口 DTO，归属 D</b>；字段形状来自 SRS §6.6）。
 *
 * <p>用静态工厂表达「哪类事件必须有哪些字段」，比一堆可空参数更难写错：
 * <ul>
 *   <li>{@link #approvePublished}：审核通过并立即发布，必须有审核标准版本、本轮提交与实际发布时间；</li>
 *   <li>{@link #approveScheduled}：审核通过但进入待发布，必须有审核标准版本与本轮提交，不得带实际发布时间；</li>
 *   <li>{@link #reject}：必须有驳回类别、驳回意见、审核标准版本与本轮提交；</li>
 *   <li>{@link #unpublish}：必须有下架原因与审核标准版本，<b>不</b>带提交轮次。</li>
 * </ul>
 * 「不写入」的字段保持 {@code null}，不写空字符串占位（SRS §6.6、api-spec §1.2）。
 *
 * <p>操作类型用 {@code String}（{@code APPROVE} / {@code REJECT} / {@code UNPUBLISH}）而不是共享枚举：
 * {@code common/enums/AuditAction} 归 H，尚未合入；本端口不复制对方的类型。
 */
public record ReviewAuditEvent(String action,
                               long articleId,
                               long actorId,
                               int reviewStandardId,
                               String reason,
                               String rejectCategory,
                               LocalDateTime publishedAt,
                               Long relatedSubmissionId,
                               boolean publishedImmediately) {

    /** 审核通过并立即发布：{@code publishedAt} 必填（AUD-04、SRS §6.6 实际发布时间规则）。 */
    public static ReviewAuditEvent approvePublished(long articleId, long actorId, int reviewStandardId,
                                                    LocalDateTime publishedAt, long relatedSubmissionId) {
        return new ReviewAuditEvent("APPROVE", articleId, actorId, reviewStandardId,
                null, null, publishedAt, relatedSubmissionId, true);
    }

    /** 审核通过但进入待发布：{@code publishedAt} 必须为 {@code null}（AUD-04）。 */
    public static ReviewAuditEvent approveScheduled(long articleId, long actorId, int reviewStandardId,
                                                    long relatedSubmissionId) {
        return new ReviewAuditEvent("APPROVE", articleId, actorId, reviewStandardId,
                null, null, null, relatedSubmissionId, false);
    }

    /** 驳回：类别与意见都必填，意见已由调用方去掉首尾空白并校验非空。 */
    public static ReviewAuditEvent reject(long articleId, long actorId, int reviewStandardId,
                                          String rejectCategory, String reason, long relatedSubmissionId) {
        return new ReviewAuditEvent("REJECT", articleId, actorId, reviewStandardId,
                reason, rejectCategory, null, relatedSubmissionId, false);
    }

    /** 下架：原因必填；下架与提交轮次无关，{@code relatedSubmissionId} 为 {@code null}。 */
    public static ReviewAuditEvent unpublish(long articleId, long actorId, int reviewStandardId, String reason) {
        return new ReviewAuditEvent("UNPUBLISH", articleId, actorId, reviewStandardId,
                reason, null, null, null, false);
    }
}
