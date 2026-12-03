package com.cmsteamwork.cms.article.review.dto;

/**
 * #18 下架请求体（api-spec §7.5）。
 *
 * <p>只有原因，没有状态字段：状态迁移由动作本身表达（X-STATE-01）。下架不关联提交轮次，
 * 因为下架的对象是「已发布」文章，而不是某一轮待审核内容。
 */
public record UnpublishRequest(String reason) {
}
