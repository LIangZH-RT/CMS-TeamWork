package com.cmsteamwork.cms.publicapi.dto;

/**
 * 导航分类的一行投影（{@code PublicArticleMapper#selectReferencedCategories}）。
 *
 * <p>每行是一个「被已发布文章引用」的分类，并带上它的父分类（若本身是二级分类）。
 * 带上父分类是为了判断整枝可见性：子分类被引用、父分类却已停用或被删除时，
 * 父分类与子分类都不应出现在导航里（BR-TAX-008）。若分两次查询再拼，
 * 两次之间数据可能变化，前后不一致的窗口会对匿名访客可见。
 *
 * <p>{@code parent*} / {@code grandparentId} 列只用于判定，<b>不会</b>出现在响应里——
 * {@code PublicCategoryNode} 只有 id / name / children。
 */
public class PublicCategoryRow {

    private Long id;
    private String name;
    private Long parentId;
    private Integer sortOrder;
    private String status;

    private String parentName;
    private Integer parentSortOrder;
    private String parentStatus;
    private Long parentDeleted;
    /** 父分类自己的 {@code parent_id}：不为空说明存在第三级，属数据异常，整枝跳过。 */
    private Long grandparentId;

    public Long getId() { return id; }

    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }

    public void setName(String name) { this.name = name; }

    public Long getParentId() { return parentId; }

    public void setParentId(Long parentId) { this.parentId = parentId; }

    public Integer getSortOrder() { return sortOrder; }

    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }

    public String getStatus() { return status; }

    public void setStatus(String status) { this.status = status; }

    public String getParentName() { return parentName; }

    public void setParentName(String parentName) { this.parentName = parentName; }

    public Integer getParentSortOrder() { return parentSortOrder; }

    public void setParentSortOrder(Integer parentSortOrder) { this.parentSortOrder = parentSortOrder; }

    public String getParentStatus() { return parentStatus; }

    public void setParentStatus(String parentStatus) { this.parentStatus = parentStatus; }

    public Long getParentDeleted() { return parentDeleted; }

    public void setParentDeleted(Long parentDeleted) { this.parentDeleted = parentDeleted; }

    public Long getGrandparentId() { return grandparentId; }

    public void setGrandparentId(Long grandparentId) { this.grandparentId = grandparentId; }
}
