package com.cmsteamwork.cms.media.dto;

import com.cmsteamwork.cms.common.enums.MediaUsage;

import java.time.LocalDateTime;

/**
 * 媒体访问判权用的行投影：media_file 行 + 其归属文章的状态 / 作者 / 是否已逻辑删除。
 *
 * <p>由 {@code MediaFileMapper.selectAccessRow} 用一条 LEFT JOIN 查出，避免 N+1。
 * 注意 article 是逻辑删除表，这里用原生 SQL 直读 {@code deleted}，不经过 MP 的逻辑删除过滤，
 * 这样文章被逻辑删除后媒体仍能被判定为不可访问（统一 404）。
 */
public class MediaAccessRow {

    private Long id;
    private Long articleId;
    private MediaUsage mediaUsage;
    private String formatCode;
    private String storageKey;
    private String originalName;
    private Long sizeBytes;
    private LocalDateTime linkedAt;

    /** 来自 media_format：响应 Content-Type 与下载扩展名。 */
    private String mimeType;
    private String extension;

    /** 归属文章状态；文章不存在时为 null。 */
    private String articleStatus;
    private Long articleAuthorId;
    /** 归属文章逻辑删除标记：0 = 未删除，非 0 = 已删除；文章不存在时为 null。 */
    private Long articleDeleted;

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

    public MediaUsage getMediaUsage() {
        return mediaUsage;
    }

    public void setMediaUsage(MediaUsage mediaUsage) {
        this.mediaUsage = mediaUsage;
    }

    public String getFormatCode() {
        return formatCode;
    }

    public void setFormatCode(String formatCode) {
        this.formatCode = formatCode;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(Long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public LocalDateTime getLinkedAt() {
        return linkedAt;
    }

    public void setLinkedAt(LocalDateTime linkedAt) {
        this.linkedAt = linkedAt;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public String getExtension() {
        return extension;
    }

    public void setExtension(String extension) {
        this.extension = extension;
    }

    public String getArticleStatus() {
        return articleStatus;
    }

    public void setArticleStatus(String articleStatus) {
        this.articleStatus = articleStatus;
    }

    public Long getArticleAuthorId() {
        return articleAuthorId;
    }

    public void setArticleAuthorId(Long articleAuthorId) {
        this.articleAuthorId = articleAuthorId;
    }

    public Long getArticleDeleted() {
        return articleDeleted;
    }

    public void setArticleDeleted(Long articleDeleted) {
        this.articleDeleted = articleDeleted;
    }
}
