package com.cmsteamwork.cms.security;

/**
 * 归属闸与媒体判权需要的最小文章视图（<b>端口定义：F</b>，实现：C）。
 *
 * <p>{@code security/} 不得反向依赖业务包（architecture.md §3.1），所以这里只定义
 * 一个窄接口与一个不含内容的快照；实现放在 {@code article/}，由 C 提供。
 * 端口先合入，C 在 M2 实现。
 *
 * <p>返回值刻意只有 {@code author_id} 与 {@code status} 两个字段：
 * 归属闸只需要回答「这篇文章是不是你的」，媒体判权只需要回答「这篇文章现在是什么状态」，
 * 任何内容字段都不应经过这条通道（BR-007 / INV-03）。
 */
public interface ArticleSecurityQuery {

    /** 按 id 查归属与状态；不存在或已逻辑删除时返回 {@code null}。 */
    ArticleSecuritySnapshot findById(long articleId);
}
