package com.cmsteamwork.cms.article.query;

import java.time.LocalDateTime;

/**
 * 留痕只读行（驳回 / 下架 / 提交审核），用于列表「最近一次驳回或下架」与
 * {@code submitted_at} / {@code current_submission_id}（SRS §7.2（3）、api-spec §4.10）。
 *
 * <p>{@code audit_log} 的写入口仍只有 H 的 {@code AuditWriter}；这里只做 SELECT。
 */
public class ArticleTrailRow {

    private Long id;
    private Long articleId;
    private String action;
    private LocalDateTime operatedAt;
    private String actorType;
    private Long actorId;
    private String actorUsername;
    private String reason;
    private String rejectCategory;

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public Long getArticleId() { return articleId; }

    public void setArticleId(Long articleId) { this.articleId = articleId; }

    public String getAction() { return action; }

    public void setAction(String action) { this.action = action; }

    public LocalDateTime getOperatedAt() { return operatedAt; }

    public void setOperatedAt(LocalDateTime operatedAt) { this.operatedAt = operatedAt; }

    public String getActorType() { return actorType; }

    public void setActorType(String actorType) { this.actorType = actorType; }

    public Long getActorId() { return actorId; }

    public void setActorId(Long actorId) { this.actorId = actorId; }

    public String getActorUsername() { return actorUsername; }

    public void setActorUsername(String actorUsername) { this.actorUsername = actorUsername; }

    public String getReason() { return reason; }

    public void setReason(String reason) { this.reason = reason; }

    public String getRejectCategory() { return rejectCategory; }

    public void setRejectCategory(String rejectCategory) { this.rejectCategory = rejectCategory; }
}
