package com.cmsteamwork.cms.security;

/**
 * 文章归属 / 状态快照（<b>端口数据：F</b>）。
 *
 * @param articleId 文章 id
 * @param authorId  归属编辑（创建后不可改，INV-08）
 * @param status    当前状态代码（6 个英文代码之一，由 G 的状态机维护；这里用 String
 *                  以避免 {@code security} 依赖 {@code article} 或后续的共享枚举）
 */
public record ArticleSecuritySnapshot(long articleId, long authorId, String status) {
}
