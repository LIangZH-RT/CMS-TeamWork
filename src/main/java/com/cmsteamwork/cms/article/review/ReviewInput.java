package com.cmsteamwork.cms.article.review;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;

/**
 * 审核请求的输入校验（<b>归属 D</b>，api-spec §3.3、§7.3～§7.7）。
 *
 * <p>只放「单条与批量共用」的三条规则，避免同一段校验在两个 Service 里各写一份：
 * <ul>
 *   <li>提交轮次标识：缺失或不是正整数 → {@code 400 40010}（BR-BATCH-005 要求批量同样校）；</li>
 *   <li>原因 / 意见：空字符串或纯空格 → {@code 400 40012}；超过 500 字符 → {@code 400 40000}；</li>
 *   <li>条目里的文章 ID：缺失或不是正整数 → {@code 400 40000}。</li>
 * </ul>
 * 校验只做「格式」，不查库：资源是否存在由 404 闸门判定，状态由 409 状态闸判定（api-spec §2.3）。
 */
final class ReviewInput {

    /** SRS §16-#3 已决：驳回意见与下架原因上限 500 字符。 */
    private static final int REASON_MAX_LENGTH = 500;

    private ReviewInput() {
    }

    static long requireSubmissionId(Long value) {
        if (value == null || value <= 0) {
            throw new ApiException(ErrorCode.SUBMISSION_ID_INVALID);
        }
        return value;
    }

    static long requireArticleId(Long value) {
        if (value == null || value <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return value;
    }

    /**
     * 校验并规范化原因 / 意见：去首尾空白后非空、且不超过 500 字符。
     *
     * <p>「纯空格视为缺失」是 SRS BR-AUDIT-003 的明确口径，不是格式偏好。
     */
    static String requireReason(String raw, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(ErrorCode.REASON_REQUIRED);
        }
        String normalized = raw.trim();
        if (normalized.length() > REASON_MAX_LENGTH) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    fieldError(fieldName, "不能超过 " + REASON_MAX_LENGTH + " 字符"));
        }
        return normalized;
    }

    /** api-spec §3.2 的 {@code data.field_errors} 形状，单条与队列校验共用。 */
    static java.util.Map<String, Object> fieldError(String field, String reason) {
        return java.util.Map.of("field_errors", java.util.List.of(
                java.util.Map.of("field", field, "reason", reason)));
    }
}
