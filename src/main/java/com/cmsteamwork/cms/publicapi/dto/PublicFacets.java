package com.cmsteamwork.cms.publicapi.dto;

import java.util.List;

/**
 * 公开列表的导航聚合（api-spec §4.14 {@code PublicFacets}，只在 {@code with_facets=true} 时返回）。
 *
 * <p>聚合范围与本次请求的 {@code category_id}、{@code tag_ids}、{@code q}、分页<b>无关</b>：
 * 导航不该随筛选变化，否则用户筛到只剩一个标签时，分类栏就会塌掉。
 *
 * <p>只含「被已发布文章引用」的启用分类与标签：没有已发布文章引用的分类、标签不出现，
 * 因此不会暴露空分类与未用标签；下架后立即不再计入（与列表同一查询口径，不缓存）。
 */
public record PublicFacets(List<PublicCategoryNode> categories, List<TagBrief> tags) {
}
