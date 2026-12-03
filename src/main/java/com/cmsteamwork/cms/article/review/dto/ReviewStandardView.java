package com.cmsteamwork.cms.article.review.dto;

import java.util.List;

/**
 * #15 当前审核标准与驳回类别（api-spec §7.2）。
 *
 * <p>{@code review_standard_version} 来自 {@code review_standard} 表（当前生效的最新一行）；
 * 审核请求<b>不</b>由客户端传版本号，由服务端写入留痕（SRS §6.1.1、BR-AUDIT-005）。
 */
public record ReviewStandardView(String reviewStandardVersion, List<RejectCategoryItem> rejectCategories) {
}
