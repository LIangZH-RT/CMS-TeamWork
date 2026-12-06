package com.cmsteamwork.cms.audit.query;

import java.time.LocalDateTime;

/**
 * #19 留痕查询的数据库行（<b>归属 H</b>，api-spec §4.13）。
 *
 * <p>字段直接对应 {@code audit_log} 列与两个只读联表结果：
 * {@code user.username}（操作人登录名）、{@code review_standard.version_code}（审核标准版本）。
 * 动作与操作人类型先以字符串接收，由 Service 转成共享枚举，避免 MyBatis 对枚举映射产生歧义。
 */
// H：查询用的行对象，比接口对象多一个审核标准版本和操作人登录名。
public class AuditLogRow {

    private Long id;
    private Long articleId;
    private String action;
    private String actorType;
    private Long actorId;
    private String actorUsername;
    private LocalDateTime operatedAt;
    private String reason;
    private String rejectCategory;
    private String reviewStandardVersion;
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

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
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

    public String getActorUsername() {
        return actorUsername;
    }

    public void setActorUsername(String actorUsername) {
        this.actorUsername = actorUsername;
    }

    public LocalDateTime getOperatedAt() {
        return operatedAt;
    }

    public void setOperatedAt(LocalDateTime operatedAt) {
        this.operatedAt = operatedAt;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getRejectCategory() {
        return rejectCategory;
    }

    public void setRejectCategory(String rejectCategory) {
        this.rejectCategory = rejectCategory;
    }

    public String getReviewStandardVersion() {
        return reviewStandardVersion;
    }

    public void setReviewStandardVersion(String reviewStandardVersion) {
        this.reviewStandardVersion = reviewStandardVersion;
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
