package com.cmsteamwork.cms.media.dto;

/**
 * 上传媒体时用来做归属 / 状态校验的文章只读投影。
 *
 * <p>只读取上传判权需要的四列，由 media 模块自己的 Mapper 直查（只读 SELECT，
 * 见 AGENTS.md §4「表所有权」）。不返回正文等敏感字段，也不经过 MP 逻辑删除过滤，
 * 以便识别“文章已逻辑删除”的情况（此时上传应返回 404）。
 */
public class ArticleBasics {

    private Long id;
    private String status;
    private Long authorId;
    private Long deleted;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public void setAuthorId(Long authorId) {
        this.authorId = authorId;
    }

    public Long getDeleted() {
        return deleted;
    }

    public void setDeleted(Long deleted) {
        this.deleted = deleted;
    }

    public boolean isDeleted() {
        return deleted != null && deleted != 0L;
    }
}
