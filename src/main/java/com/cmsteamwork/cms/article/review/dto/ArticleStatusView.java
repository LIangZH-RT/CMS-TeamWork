package com.cmsteamwork.cms.article.review.dto;

/**
 * #17 驳回与 #18 下架的响应（api-spec §7.4、§7.5）：文章 ID + 新状态。
 *
 * <p>状态用 {@code String}：共享枚举 {@code common/enums/ArticleStatus} 归 H，尚未合入，
 * 本 DTO 不复制对方的类型（team-division.md §3.5 第 11 条）。JSON 输出与枚举逐字相同。
 */
public record ArticleStatusView(long id, String status) {
}
