package com.cmsteamwork.cms.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.AuditAction;

import java.time.LocalDateTime;

/**
 * 流程留痕行（{@code audit_log}，<b>表所有者 H</b>，见 doc/db/schema.md、V9 迁移）。
 *
 * <p>本实体只用于 <b>INSERT</b>：{@code audit/} 包不提供 update / delete 方法（INV-04、BR-AUDIT-001）。
 * 字段的可空语义直接对应 SRS §6.6 的「不写入即 NULL」：
 * 驳回才有 {@code rejectCategoryCode}，驳回与下架才有 {@code reason}，
 * 审核通过且立即发布才有 {@code publishedAt}，审核通过与驳回才有 {@code relatedSubmissionId}。
 */
@TableName("audit_log")
public class AuditLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long articleId;

    /** 取值域见 {@link com.cmsteamwork.cms.common.enums.AuditAction}；{@code @EnumValue} 让 MP 读写 {@code code()}。 */
    private AuditAction action;

    /** {@code USER} / {@code SYSTEM}；审核流写出的都是 {@code USER}。 */
    private String actorType;

    private Long actorId;

    private LocalDateTime createdAt;

    private String reason;

    private String rejectCategoryCode;

    private Integer reviewStandardId;

    private LocalDateTime publishedAt;

    private LocalDateTime scheduleFrom;

    private LocalDateTime scheduleTo;

    private Long relatedApprovalId;

    private Long relatedSubmissionId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public AuditAction getAction() {
        return action;
    }

    public void setAction(AuditAction action) {
        this.action = action;
    }

    public String getActorType() {
        return actorType;
    }

    public void setActorType(String actorType) {
        this.actorType = actorType;
    }

    public Long getActorId() {
        return actorId;
    }

    public void setActorId(Long actorId) {
        this.actorId = actorId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getRejectCategoryCode() {
        return rejectCategoryCode;
    }

    public void setRejectCategoryCode(String rejectCategoryCode) {
        this.rejectCategoryCode = rejectCategoryCode;
    }

    public Integer getReviewStandardId() {
        return reviewStandardId;
    }

    public void setReviewStandardId(Integer reviewStandardId) {
        this.reviewStandardId = reviewStandardId;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public LocalDateTime getScheduleFrom() {
        return scheduleFrom;
    }

    public void setScheduleFrom(LocalDateTime scheduleFrom) {
        this.scheduleFrom = scheduleFrom;
    }

    public LocalDateTime getScheduleTo() {
        return scheduleTo;
    }

    public void setScheduleTo(LocalDateTime scheduleTo) {
        this.scheduleTo = scheduleTo;
    }

    public Long getRelatedApprovalId() {
        return relatedApprovalId;
    }

    public void setRelatedApprovalId(Long relatedApprovalId) {
        this.relatedApprovalId = relatedApprovalId;
    }

    public Long getRelatedSubmissionId() {
        return relatedSubmissionId;
    }

    public void setRelatedSubmissionId(Long relatedSubmissionId) {
        this.relatedSubmissionId = relatedSubmissionId;
    }
}
