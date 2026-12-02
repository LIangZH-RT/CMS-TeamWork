package com.cmsteamwork.cms.media.dto;

import com.cmsteamwork.cms.common.enums.MediaUsage;

import java.time.LocalDateTime;

/**
 * 媒体上传响应（api-spec §4.9）。
 *
 * <p>字段全部以 snake_case 输出（{@code JacksonConfig} 已全局配置 SNAKE_CASE）。
 * {@code url} 是站内相对地址（如 {@code /api/media/123}），不拼主机名；
 * {@code downloadUrl} 是附件下载地址（{@code /api/media/123/download}，FR-MEDIA-005）。
 */
public class MediaView {

    private Long mediaId;
    private Long articleId;
    private MediaUsage usage;
    private String url;
    private String downloadUrl;
    private String mimeType;
    private String originalName;
    private Long size;
    /** 是否已保存进文章引用（api-spec §4.9：刚上传时为 false）。 */
    private boolean linked;
    private LocalDateTime createdAt;

    public Long getMediaId() {
        return mediaId;
    }

    public void setMediaId(Long mediaId) {
        this.mediaId = mediaId;
    }

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public MediaUsage getUsage() {
        return usage;
    }

    public void setUsage(MediaUsage usage) {
        this.usage = usage;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public Long getSize() {
        return size;
    }

    public void setSize(Long size) {
        this.size = size;
    }

    public String getDownloadUrl() {
        return downloadUrl;
    }

    public void setDownloadUrl(String downloadUrl) {
        this.downloadUrl = downloadUrl;
    }

    public boolean isLinked() {
        return linked;
    }

    public void setLinked(boolean linked) {
        this.linked = linked;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
