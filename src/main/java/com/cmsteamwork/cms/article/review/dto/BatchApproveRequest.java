package com.cmsteamwork.cms.article.review.dto;

import java.util.List;

/**
 * #40 批量审核通过请求体（api-spec §7.6）。
 *
 * <p><b>刻意不加 {@code @NotEmpty} / {@code @Size}</b>：条目数校验必须在去重之后由 Service 完成，
 * 且失败码是专用的 {@code 400 40017 BATCH_SIZE_INVALID}；用 Bean Validation 只会得到通用的
 * {@code 400 40000}（api-spec §4.18）。
 */
public record BatchApproveRequest(List<BatchApproveItem> items) {
}
