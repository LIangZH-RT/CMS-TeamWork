package com.cmsteamwork.cms.publicapi.dto;

/**
 * 分类摘要（api-spec §4.7 {@code CategoryBrief}）：只给 {@code id}、{@code name}。
 *
 * <p>公开白名单（SRS §8.2）只允许分类 ID 与名称，因此这里刻意<b>没有</b>
 * {@code parent_id} / {@code status} / {@code in_use} / 时间字段——不是忘了加，
 * 是多加一个字段就扩大一次匿名可见面。
 *
 * <p>注意与公开导航的树形节点 {@link PublicCategoryNode} 区分：文章自身的分类是扁平的，
 * 且分类即使已停用也照常返回名称（BR-TAX-008）。
 */
public record CategoryBrief(Long id, String name) {
}
