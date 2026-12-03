package com.cmsteamwork.cms.article.query;

/**
 * 分类只读投影（校验 {@code category_id} 是否存在、是否停用、父分类是否停用）。
 *
 * <p>表所有者是 F；C 在保存文章时只读校验，分类本身的增删改仍由 F 的 {@code taxonomy/} 负责。
 */
public class CategoryRow {

    private Long id;
    private Long parentId;
    private String name;
    private String status;
    private Long deleted;

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public Long getParentId() { return parentId; }

    public void setParentId(Long parentId) { this.parentId = parentId; }

    public String getName() { return name; }

    public void setName(String name) { this.name = name; }

    public String getStatus() { return status; }

    public void setStatus(String status) { this.status = status; }

    public Long getDeleted() { return deleted; }

    public void setDeleted(Long deleted) { this.deleted = deleted; }

    public boolean isDeleted() {
        return deleted != null && deleted != 0L;
    }
}
