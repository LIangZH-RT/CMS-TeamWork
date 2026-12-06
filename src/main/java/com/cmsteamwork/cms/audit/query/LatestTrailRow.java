package com.cmsteamwork.cms.audit.query;

import java.time.LocalDateTime;

/**
 * 最近一次驳回 / 下架的行（<b>归属 H</b>，SRS §7.2（3）、architecture.md §5.6）。
 *
 * <p>只取 {@code REJECT} / {@code UNPUBLISH} 两类，跨类型按操作时间取最新一条；
 * 文章后续重新提交、审核通过、再次发布都<b>不清除</b>该值。
 */
// H：最近驳回/下架的查询行，只装列表要展示的字段。
public class LatestTrailRow {

    private Long articleId;
    private String action;
    private String reason;
    private String rejectCategory;
    private String actorType;
    private Long actorId;
    private String actorUsername;
    private LocalDateTime operatedAt;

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
}
