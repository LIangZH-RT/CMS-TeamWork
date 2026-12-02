package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.common.enums.AuditAction;

import java.time.LocalDateTime;

/**
 * 一条待写入的留痕（<b>归属 H</b>，SRS §6.6 字段规则表）。
 *
 * <p>用不可变 record + 静态工厂表达「哪类事件必须有哪些字段」，比一堆可空参数的构造函数更难写错：
 * <ul>
 *   <li>{@link #approve}：必须有审核标准版本与本轮提交；立即发布时另带实际发布时间；</li>
 *   <li>{@link #reject}：必须有驳回类别、驳回意见、审核标准版本与本轮提交；</li>
 *   <li>{@link #unpublish}：必须有下架原因与审核标准版本，<b>不</b>带提交轮次。</li>
 * </ul>
 * 「不写入」的字段保持 {@code null}，不写空字符串占位（SRS §6.6、api-spec §1.2）。
 */
public record AuditRecord(AuditAction action,
                          long articleId,
                          Long actorId,
                          Integer reviewStandardId,
                          String reason,
                          String rejectCategory,
                          LocalDateTime publishedAt,
                          Long relatedSubmissionId) {

    /** 审核通过：{@code publishedAt} 仅在「立即发布」时非空；进入待发布时为 {@code null}。 */
    public static AuditRecord approve(long articleId, long actorId, int reviewStandardId,
                                     LocalDateTime publishedAt, long relatedSubmissionId) {
        return new AuditRecord(AuditAction.APPROVE, articleId, actorId, reviewStandardId,
                null, null, publishedAt, relatedSubmissionId);
    }

    /** 驳回：类别与意见都必填，意见已由调用方去掉首尾空白并校验非空。 */
    public static AuditRecord reject(long articleId, long actorId, int reviewStandardId,
                                     String rejectCategory, String reason, long relatedSubmissionId) {
        return new AuditRecord(AuditAction.REJECT, articleId, actorId, reviewStandardId,
                reason, rejectCategory, null, relatedSubmissionId);
    }

    /** 下架：原因必填；下架与提交轮次无关，{@code relatedSubmissionId} 为 {@code null}。 */
    public static AuditRecord unpublish(long articleId, long actorId, int reviewStandardId, String reason) {
        return new AuditRecord(AuditAction.UNPUBLISH, articleId, actorId, reviewStandardId,
                reason, null, null, null);
    }
}
