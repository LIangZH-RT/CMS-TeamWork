package com.cmsteamwork.cms.publicapi.dto;

import java.util.List;

/**
 * 公开导航用的分类节点（api-spec v0.3 §4.7.1 {@code CategoryNode}）。
 *
 * <p>只含公开白名单允许的 {@code id} / {@code name} 与 {@code children}：
 * {@code parent_id}、{@code sort_order}、{@code status}、{@code in_use} 一律不带进匿名响应。
 * 排序在 SQL / 组装阶段完成，字段里没有 {@code sort_order}，所以响应不会泄露排序值。
 *
 * <p>分类最多两级（BR-TAX-006），因此二级节点的 {@code children} 恒为 {@code []}；
 * 字段仍然存在，是为了让前端的树形渲染只有一种形状，不必按层级分支。
 *
 * <p>树只含<b>启用</b>分类，父分类停用时整枝不出现（BR-TAX-008）；
 * 这与列表项里的 {@link CategoryBrief} 不同——文章自身的分类即使停用也照常返回名称。
 */
public record PublicCategoryNode(Long id, String name, List<PublicCategoryNode> children) {
}
