package com.cmsteamwork.cms.publicapi.dto;

/**
 * 文章 → 标签的联表行（{@code PublicArticleMapper#selectTagsOf} / {@code selectTagsOfArticles}）。
 *
 * <p>列名映射：{@code tag_id} → {@code tagId}，{@code name} → {@code name}。
 * 与 {@code article/} 的同名投影分开定义：{@code publicapi} 不得被后台包依赖，
 * 也不反向 import 后台包的类（arch §3.1）。
 */
public class TagRow {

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
