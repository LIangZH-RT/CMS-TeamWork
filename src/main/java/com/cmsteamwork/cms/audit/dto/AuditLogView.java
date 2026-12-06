package com.cmsteamwork.cms.audit.dto;

import com.cmsteamwork.cms.common.enums.AuditAction;

import java.time.LocalDateTime;

/**
 * 文章留痕视图（api-spec §4.13 {@code AuditLog}，<b>归属 H</b>，#19）。
 *
 * <p>所有「不写入」的字段一律返回 {@code null}，不用空字符串占位：
 * <ul>
 *   <li>{@code reason}：只在 {@code REJECT}（驳回意见）、{@code UNPUBLISH}（下架原因）有值；</li>
 *   <li>{@code rejectCategory}：只在 {@code REJECT} 有值；</li>
 *   <li>{@code reviewStandardVersion}：只在 {@code APPROVE} / {@code REJECT} / {@code UNPUBLISH} 有值；</li>
 *   <li>{@code publishedAt}：只在「审核通过且立即发布」与 {@code AUTO_PUBLISH} 有值；</li>
 *   <li>{@code scheduleChange}：只在 {@code RESCHEDULE} 有值；</li>
 *   <li>{@code relatedApprovalId}：只在 {@code AUTO_PUBLISH} 有值；</li>
 *   <li>{@code relatedSubmissionId}：只在 {@code APPROVE} / {@code REJECT} 有值。</li>
 * </ul>
 */
// H：#19 返回的留痕对象，字段按 api-spec §4.13。
public record AuditLogView(long id,
                           long articleId,
                           AuditAction action,
                           AuditActorView operator,
                           LocalDateTime operatedAt,
                           String reason,
                           String rejectCategory,
                           String reviewStandardVersion,
                           LocalDateTime publishedAt,
                           ScheduleChangeView scheduleChange,
                           Long relatedApprovalId,
                           Long relatedSubmissionId) {
}
