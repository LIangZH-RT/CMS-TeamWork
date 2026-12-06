package com.cmsteamwork.cms.publicapi.dto;

import java.time.LocalDateTime;

/**
 * 公开列表 / 详情的一行扁平投影，只在 {@code publicapi} 内部使用，不外露。
 *
 * <p><b>为什么不用 {@code Map}：</b>手写 XML 的 {@code resultType} 走 setter 或构造器映射，
 * 列名拼错会静默得到 {@code null}；显式的 getter 投影在同样的拼错下只是「字段为 null」，
 * 一旦换成 record 还能在构造时暴露缺列。映射列名见 {@code PublicArticleMapper.xml}。
 */
public class PublicArticleRow {

    private Long id;
    private String title;
    private String excerpt;
    private LocalDateTime publishedAt;
    private Long categoryId;
    private String categoryName;
    private Long coverMediaId;
    private Long audioMediaId;
    private String content;

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getExcerpt() { return excerpt; }

    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }

    public LocalDateTime getPublishedAt() { return publishedAt; }

    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }

    public Long getCategoryId() { return categoryId; }

    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }

    public String getCategoryName() { return categoryName; }

    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }

    public Long getCoverMediaId() { return coverMediaId; }

    public void setCoverMediaId(Long coverMediaId) { this.coverMediaId = coverMediaId; }

    public Long getAudioMediaId() { return audioMediaId; }

    public void setAudioMediaId(Long audioMediaId) { this.audioMediaId = audioMediaId; }

    public String getContent() { return content; }

    public void setContent(String content) { this.content = content; }
}
