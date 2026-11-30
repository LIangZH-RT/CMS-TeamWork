package com.cmsteamwork.cms.taxonomy.dto;

import java.util.List;

/**
 * #39 同级批量排序请求体（api-spec §9.4.2）。
 * {@code parent_id} 为 {@code null} 表示一级分类；{@code items} 1～50 条。
 */
public record CategorySortRequest(Long parentId, List<Item> items) {

    public record Item(Long id, Integer sortOrder) {
    }
}
