package com.cmsteamwork.cms.article.query;

/** 文章 → 标签联表行（列表 / 详情批量装载标签用，避免 N+1）。 */
public class ArticleTagRow {

    private Long articleId;
    private Long tagId;
    private String name;

    public Long getArticleId() { return articleId; }

    public void setArticleId(Long articleId) { this.articleId = articleId; }

    public Long getTagId() { return tagId; }

    public void setTagId(Long tagId) { this.tagId = tagId; }

    public String getName() { return name; }

    public void setName(String name) { this.name = name; }
}
