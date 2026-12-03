package com.cmsteamwork.cms.taxonomy.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.CategoryStatus;

import java.time.LocalDateTime;

/**
 * 分类实体（<b>表所有者 F</b>，schema.md §4.3、SRS BR-TAX-001/006~009）。
 *
 * <p>{@code deleted} 必须是 {@link Long}：MyBatis-Plus 只在字段是 String 时给
 * {@code delval} 加引号，声明成 String 会拼出 {@code deleted = 'id'}（schema.md §1）。
 *
 * <p>逻辑删除的写入口是 {@code CategoryMapper#logicDelete} 里显式的
 * {@code SET deleted = id}，不依赖 {@code delval} 的拼接行为；本类上的
 * {@code @TableLogic} 只负责查询时自动追加 {@code deleted = 0}。
 */
@TableName("category")
public class Category {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("parent_id")
    private Long parentId;

    private String name;

    @TableField("sort_order")
    private Integer sortOrder;

    private CategoryStatus status;

    @TableLogic(value = "0", delval = "id")
    private Long deleted;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public CategoryStatus getStatus() {
        return status;
    }

    public void setStatus(CategoryStatus status) {
        this.status = status;
    }

    public Long getDeleted() {
        return deleted;
    }

    public void setDeleted(Long deleted) {
        this.deleted = deleted;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
