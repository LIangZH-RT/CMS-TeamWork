package com.cmsteamwork.cms.article.review.dto;

import java.util.List;

/**
 * #41 批量下架请求体（api-spec §7.7）。
 *
 * <p>{@code reason} 由本批所有条目共用（BR-BATCH-001）；条目 ID 去重后 1～50 条，
 * 校验同样由 Service 完成（见 {@link BatchApproveRequest} 的说明）。
 */
public record BatchUnpublishRequest(List<Long> articleIds, String reason) {
}
