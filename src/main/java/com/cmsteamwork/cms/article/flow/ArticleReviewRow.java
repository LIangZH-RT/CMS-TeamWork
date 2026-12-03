package com.cmsteamwork.cms.article.flow;

import com.cmsteamwork.cms.common.enums.ArticleStatus;

import java.time.LocalDateTime;

/**
 * 审核流在行锁内读到的文章快照（{@code article} 表，<b>所有者 C</b>；读取方法归 G）。
 *
 * <p>只含状态迁移需要的四列：状态、预定发布时间、实际发布时间。标题、正文等内容字段
 * <b>刻意不读</b>——审核接口的 DTO 与查询里都没有内容字段，管理员不能改内容（INV-03、BR-007）。
 *
 * <p><b>TEAM-ACK</b>：本类与 {@code ArticleLockMapper} 由 D 在 #21 补上，待 G / C 认领。
 * G 的完整状态机合入后，行锁读取应并入 {@code ArticleStateMachine}，本类删除。
 */
public class ArticleReviewRow {

    private Long id;
    private ArticleStatus status;
    private LocalDateTime scheduledPublishTime;
    private LocalDateTime publishedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public ArticleStatus getStatus() {
        return status;
    }

    public void setStatus(ArticleStatus status) {
        this.status = status;
    }

    public LocalDateTime getScheduledPublishTime() {
        return scheduledPublishTime;
    }

    public void setScheduledPublishTime(LocalDateTime scheduledPublishTime) {
        this.scheduledPublishTime = scheduledPublishTime;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }
}
