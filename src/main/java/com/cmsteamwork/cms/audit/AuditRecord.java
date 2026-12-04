package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.common.enums.AuditAction;

import java.time.LocalDateTime;

/**
 * 一条待写入的留痕（<b>归属 H</b>，SRS §6.6 字段规则表）。
 *
 * <p>用不可变 record + 静态工厂表达「哪类事件必须有哪些字段」，比一堆可空参数的构造函数更难写错：
 * <ul>
 *   <li>{@link #approvePublished}：审核通过并立即发布，必须有审核标准版本、本轮提交与实际发布时间；</li>
 *   <li>{@link #approveScheduled}：审核通过但进入待发布，必须有审核标准版本与本轮提交，不得带实际发布时间；</li>
 *   <li>{@link #reject}：必须有驳回类别、驳回意见、审核标准版本与本轮提交；</li>
 *   <li>{@link #unpublish}：必须有下架原因与审核标准版本，<b>不</b>带提交轮次；</li>
 *   <li>{@link #submit}：提交审核，操作人、文章必填（G 状态机）；</li>
 *   <li>{@link #withdraw}：撤回，操作人、文章必填（G 状态机）；</li>
 *   <li>{@link #reschedule}：改期，必须有变更前后时间（from/to），操作人、文章必填（G 状态机）。</li>
 * </ul>
 * 「不写入」的字段保持 {@code null}，不写空字符串占位（SRS §6.6、api-spec §1.2）。
 *
 * <p>2026-12-04 扩展：增加 {@code scheduleFrom} / {@code scheduleTo} 字段，为 G 的改期留痕提供写入入口。
 * 审核流的 APPROVE/REJECT/UNPUBLISH 三类事件始终传 {@code null}（AuditLogEntity 已预留这两列）。
 */
public record AuditRecord(AuditAction action,
                          long articleId,
                          Long actorId,
                          Integer reviewStandardId,
                          String reason,
                          String rejectCategory,
                          LocalDateTime publishedAt,
                          Long relatedSubmissionId,
                          boolean publishedImmediately,
                          LocalDateTime scheduleFrom,
                          LocalDateTime scheduleTo) {

    /** 审核通过并立即发布：{@code publishedAt} 必填（AUD-04、SRS §6.6 实际发布时间规则）。 */
    public static AuditRecord approvePublished(long articleId, long actorId, int reviewStandardId,
                                               LocalDateTime publishedAt, long relatedSubmissionId) {
        return new AuditRecord(AuditAction.APPROVE, articleId, actorId, reviewStandardId,
                null, null, publishedAt, relatedSubmissionId, true, null, null);
    }

    /** 审核通过但进入待发布：{@code publishedAt} 必须为 {@code null}（AUD-04）。 */
    public static AuditRecord approveScheduled(long articleId, long actorId, int reviewStandardId,
                                               long relatedSubmissionId) {
        return new AuditRecord(AuditAction.APPROVE, articleId, actorId, reviewStandardId,
                null, null, null, relatedSubmissionId, false, null, null);
    }

    /** 驳回：类别与意见都必填，意见已由调用方去掉首尾空白并校验非空。 */
    public static AuditRecord reject(long articleId, long actorId, int reviewStandardId,
                                     String rejectCategory, String reason, long relatedSubmissionId) {
        return new AuditRecord(AuditAction.REJECT, articleId, actorId, reviewStandardId,
                reason, rejectCategory, null, relatedSubmissionId, false, null, null);
    }

    /** 下架：原因必填；下架与提交轮次无关，{@code relatedSubmissionId} 为 {@code null}。 */
    public static AuditRecord unpublish(long articleId, long actorId, int reviewStandardId, String reason) {
        return new AuditRecord(AuditAction.UNPUBLISH, articleId, actorId, reviewStandardId,
                reason, null, null, null, false, null, null);
    }

    /**
     * 提交审核（G 的状态机，SRS §6.6 SUBMIT）。
     * 不需要审核标准、原因、发布时间、改期时间——留痕只记"谁在什么时候提交了哪篇"。
     */
    public static AuditRecord submit(long articleId, long actorId) {
        return new AuditRecord(AuditAction.SUBMIT, articleId, actorId, null,
                null, null, null, null, false, null, null);
    }

    /**
     * 撤回（G 的状态机，SRS §6.6 WITHDRAW）。
     * 同提交，不需要额外字段。
     */
    public static AuditRecord withdraw(long articleId, long actorId) {
        return new AuditRecord(AuditAction.WITHDRAW, articleId, actorId, null,
                null, null, null, null, false, null, null);
    }

    /**
     * 改期（G 的状态机，SRS §6.6 RESCHEDULE）。
     * 必须带变更前后的预定发布时间，两者都非空。
     */
    public static AuditRecord reschedule(long articleId, long actorId,
                                         LocalDateTime from, LocalDateTime to) {
        return new AuditRecord(AuditAction.RESCHEDULE, articleId, actorId, null,
                null, null, null, null, false, from, to);
    }
}
