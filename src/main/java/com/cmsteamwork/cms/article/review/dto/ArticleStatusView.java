package com.cmsteamwork.cms.article.review.dto;

import com.cmsteamwork.cms.common.enums.ArticleStatus;

/**
 * #17 驳回与 #18 下架的响应（api-spec §7.4、§7.5）：文章 ID + 新状态。
 */
public record ArticleStatusView(long id, ArticleStatus status) {
}
