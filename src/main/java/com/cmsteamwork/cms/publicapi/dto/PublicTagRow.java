package com.cmsteamwork.cms.publicapi.dto;

/**
 * 导航标签的一行投影（{@code PublicArticleMapper#selectReferencedTags}）。
 */
public class PublicTagRow {

    private Long id;
    private String name;

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }

    public void setName(String name) { this.name = name; }
}
