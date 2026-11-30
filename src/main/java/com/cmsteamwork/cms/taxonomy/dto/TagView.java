package com.cmsteamwork.cms.taxonomy.dto;

import java.time.LocalDateTime;

/**
 * 标签视图（api-spec §4.6）：字段与 {@link CategoryView} 的公共部分一致，
 * 没有 {@code parent_id} / {@code sort_order} / {@code status} / {@code children}。
 */
public record TagView(
        Long id,
        String name,
        boolean inUse,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
