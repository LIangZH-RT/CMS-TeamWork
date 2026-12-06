package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.common.enums.ActorType;
import com.cmsteamwork.cms.common.enums.AuditAction;

import java.time.LocalDateTime;

/**
 * 一条待写入的留痕（<b>归属 H</b>，SRS §6.6 字段规则表）。
 *
 * <p>用不可变 record + 静态工厂表达「哪类事件必须有哪些字段」，比一堆可空参数的构造函数更难写错。
 * 7 类事件与工厂方法一一对应：
 * <ul>
 *   <li>{@link #submit} / {@link #withdraw}：提交审核、撤回，只需文章与操作人；</li>
 *   <li>{@link #reschedule}：改期，必须带变更前后时间；</li>
 *   <li>{@link #approvePublished}：审核通过并立即发布，必须有审核标准版本、本轮提交与实际发布时间；</li>
 *   <li>{@link #approveScheduled}：审核通过但进入待发布，必须有审核标准版本与本轮提交，不得带实际发布时间；</li>
 *   <li>{@link #reject}：必须有驳回类别、驳回意见、审核标准版本与本轮提交；</li>
 *   <li>{@link #unpublish}：必须有下架原因与审核标准版本，<b>不</b>带提交轮次；</li>
 *   <li>{@link #autoPublish}：到期自动发布，操作人是系统，必须有实际发布时间与所依据的审核通过留痕。</li>
 * </ul>
 * 「不写入」的字段保持 {@code null}，不写空字符串占位（SRS §6.6、api-spec §1.2）。
 */
// H：一条留痕的内容。不同事件用不同工厂方法，免得调用方漏字段。
public record AuditRecord(AuditAction action,
                          long articleId,
                          ActorType actorType,
                          Long actorId,
                          Integer reviewStandardId,
                          String reason,
                          String rejectCategory,
                          LocalDateTime publishedAt,
                          LocalDateTime scheduleFrom,
                          LocalDateTime scheduleTo,
                          Long relatedApprovalId,
                          Long relatedSubmissionId,
                          boolean publishedImmediately) {

    /** 提交审核（归属编辑）：只写文章、操作人与操作时间。 */
    // 提交和撤回只需要文章和操作人，别的字段都不写。
    public static AuditRecord submit(long articleId, long actorId) {
        return new AuditRecord(AuditAction.SUBMIT, articleId, ActorType.USER, actorId,
                null, null, null, null, null, null, null, null, false);
    }

    /** 撤回（归属编辑）：只需文章与操作人。 */
    public static AuditRecord withdraw(long articleId, long actorId) {
        return new AuditRecord(AuditAction.WITHDRAW, articleId, ActorType.USER, actorId,
                null, null, null, null, null, null, null, null, false);
    }

    /** 改期（归属编辑）：必须记录变更前后的预定时间（SRS §6.6）。 */
    public static AuditRecord reschedule(long articleId, long actorId,
                                         LocalDateTime scheduleFrom, LocalDateTime scheduleTo) {
        return new AuditRecord(AuditAction.RESCHEDULE, articleId, ActorType.USER, actorId,
                null, null, null, null, scheduleFrom, scheduleTo, null, null, false);
    }

    /** 审核通过并立即发布：{@code publishedAt} 必填（AUD-04、SRS §6.6 实际发布时间规则）。 */
    // 审核通过分两种：立即发布要带发布时间，进待发布不能带。
    public static AuditRecord approvePublished(long articleId, long actorId, int reviewStandardId,
                                               LocalDateTime publishedAt, long relatedSubmissionId) {
        return new AuditRecord(AuditAction.APPROVE, articleId, ActorType.USER, actorId,
                reviewStandardId, null, null, publishedAt, null, null, null, relatedSubmissionId, true);
    }

    /** 审核通过但进入待发布：{@code publishedAt} 必须为 {@code null}（AUD-04）。 */
    public static AuditRecord approveScheduled(long articleId, long actorId, int reviewStandardId,
                                               long relatedSubmissionId) {
        return new AuditRecord(AuditAction.APPROVE, articleId, ActorType.USER, actorId,
                reviewStandardId, null, null, null, null, null, null, relatedSubmissionId, false);
    }

    /** 驳回：类别与意见都必填，意见已由调用方去掉首尾空白并校验非空。 */
    public static AuditRecord reject(long articleId, long actorId, int reviewStandardId,
                                     String rejectCategory, String reason, long relatedSubmissionId) {
        return new AuditRecord(AuditAction.REJECT, articleId, ActorType.USER, actorId,
                reviewStandardId, reason, rejectCategory, null, null, null, null, relatedSubmissionId, false);
    }

    /** 下架：原因必填；下架与提交轮次无关，{@code relatedSubmissionId} 为 {@code null}。 */
    public static AuditRecord unpublish(long articleId, long actorId, int reviewStandardId, String reason) {
        return new AuditRecord(AuditAction.UNPUBLISH, articleId, ActorType.USER, actorId,
                reviewStandardId, reason, null, null, null, null, null, null, false);
    }

    /** 到期自动发布：系统主体，必须有实际发布时间与所依据的审核通过留痕（SRS §6.6）。 */
    // 到期发布是系统操作，没有账号 id，但要关联当时的审核通过记录。
    public static AuditRecord autoPublish(long articleId, LocalDateTime publishedAt, long relatedApprovalId) {
        return new AuditRecord(AuditAction.AUTO_PUBLISH, articleId, ActorType.SYSTEM, null,
                null, null, null, publishedAt, null, null, relatedApprovalId, null, false);
    }
}
