package com.cmsteamwork.cms.article.query;

import java.time.LocalDateTime;

/**
 * 文章列表 / 详情的一行扁平投影（<b>归属 C</b>）。
 *
 * <p>只用于本包内的 Select 结果承接，不直接对外输出：对外结构由
 * {@code ArticleView} / {@code ArticleListItemView} 组装，避免把 {@code deleted}、
 * {@code cover_media_id} 这类内部列泄露到接口（api-spec §8.2 公开白名单同理）。
 *
 * <p>{@code hasTrail} 是 {@code EXISTS(audit_log)} 的派生列，用于计算
 * {@code allowed_actions} 里的 {@code DELETE}：只有「从未提交过」的草稿才可删（BR-DEL-001）。
 */
public class ArticleRow {

    private Long id;
    private Long authorId;
    private String authorUsername;
    private Long categoryId;
    private String categoryName;
    private String title;
    private String excerpt;
    private String content;
    private Long coverMediaId;
    private Long audioMediaId;
    private LocalDateTime scheduledPublishTime;
    private String status;
    private LocalDateTime publishedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer version;
    private Boolean hasTrail;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExcerpt() {
        return excerpt;
    }

    public void setExcerpt(String excerpt) {
        this.excerpt = excerpt;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Long getCoverMediaId() {
        return coverMediaId;
    }

    public void setCoverMediaId(Long coverMediaId) {
        this.coverMediaId = coverMediaId;
    }

    public Long getAudioMediaId() {
        return audioMediaId;
    }

    public void setAudioMediaId(Long audioMediaId) {
        this.audioMediaId = audioMediaId;
    }

    public LocalDateTime getScheduledPublishTime() {
        return scheduledPublishTime;
    }

    public void setScheduledPublishTime(LocalDateTime scheduledPublishTime) {
        this.scheduledPublishTime = scheduledPublishTime;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public Boolean getHasTrail() {
        return hasTrail;
    }

    public void setHasTrail(Boolean hasTrail) {
        this.hasTrail = hasTrail;
    }
}
