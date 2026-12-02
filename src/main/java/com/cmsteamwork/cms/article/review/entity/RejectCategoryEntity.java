package com.cmsteamwork.cms.article.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 驳回类别字典行（{@code reject_category}，<b>表所有者 D</b>，V8 迁移）。
 *
 * <p>字典运行时只读：改类别要新增迁移，本模块只有查询（BR-CONTENT-005、BR-RBAC-002 的同类约定）。
 * {@code category_group}（COMPLIANCE / QUALITY / OTHER）是分组展示用的建议字段，接口不返回。
 */
@TableName("reject_category")
public class RejectCategoryEntity {

    /** 英文代码，与接口输出同一套（api-spec §4.1）。 */
    @TableId(value = "code", type = IdType.INPUT)
    private String code;

    private String label;

    private String categoryGroup;

    private Integer sortOrder;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getCategoryGroup() {
        return categoryGroup;
    }

    public void setCategoryGroup(String categoryGroup) {
        this.categoryGroup = categoryGroup;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
