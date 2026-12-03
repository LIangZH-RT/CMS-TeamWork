package com.cmsteamwork.cms.taxonomy.dto;

import com.cmsteamwork.cms.common.enums.CategoryStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分类视图（api-spec §4.5）。
 *
 * <p>{@code children} 只在一级分类上非空（#20 返回分类树）；二级分类的 {@code children}
 * 恒为 {@code []}。字段名由 Jackson 的 snake_case 策略输出为
 * {@code parent_id} / {@code sort_order} / {@code in_use} / {@code created_at} / {@code updated_at}。
 */
public record CategoryView(
        Long id,
        String name,
        Long parentId,
        Integer sortOrder,
        CategoryStatus status,
        boolean inUse,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<CategoryView> children) {
}
