package com.cmsteamwork.cms.article.review.query;

import java.time.LocalDateTime;

/**
 * 审核队列的联表结果行（<b>归属 D</b> 的只读查询，team-division.md §3.5 第 1 条允许只读联表）。
 *
 * <p>一次分页查询就带出作者、分类、提交时间与当前提交轮次，避免逐行再查（N+1）；
 * 标签是另一条「按本页文章 ID 批量查」的查询，同样不是逐行查。
 *
 * <p>字段名与 XML 里的列别名一一对应（下划线转驼峰由 MyBatis 配置完成）。
 */
public class ReviewQueueRow {

    private Long id;
    private String title;
    private Long authorId;
    private String authorUsername;
    private Long categoryId;
    private String categoryName;
    private LocalDateTime scheduledPublishTime;
    private LocalDateTime submittedAt;
    private Long currentSubmissionId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public void setAuthorId(Long authorId) {
        this.authorId = authorId;
    }

    public String getAuthorUsername() {
        return authorUsername;
    }

    public void setAuthorUsername(String authorUsername) {
        this.authorUsername = authorUsername;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public LocalDateTime getScheduledPublishTime() {
        return scheduledPublishTime;
    }

    public void setScheduledPublishTime(LocalDateTime scheduledPublishTime) {
        this.scheduledPublishTime = scheduledPublishTime;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public Long getCurrentSubmissionId() {
        return currentSubmissionId;
    }

    public void setCurrentSubmissionId(Long currentSubmissionId) {
        this.currentSubmissionId = currentSubmissionId;
    }
}
