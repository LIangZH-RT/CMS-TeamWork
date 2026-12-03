package com.cmsteamwork.cms.article.query;

/** 文章媒体行（封面 / 音频 / 正文图片的 id、用途、MIME、大小），只读投影。 */
public class ArticleMediaRow {

    private Long mediaId;
    private Long articleId;
    private String usage;
    private String mimeType;
    private Long sizeBytes;

    public Long getMediaId() { return mediaId; }

    public void setMediaId(Long mediaId) { this.mediaId = mediaId; }

    public Long getArticleId() { return articleId; }

    public void setArticleId(Long articleId) { this.articleId = articleId; }

    public String getUsage() { return usage; }

    public void setUsage(String usage) { this.usage = usage; }

    public String getMimeType() { return mimeType; }

    public void setMimeType(String mimeType) { this.mimeType = mimeType; }

    public Long getSizeBytes() { return sizeBytes; }

    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
}
