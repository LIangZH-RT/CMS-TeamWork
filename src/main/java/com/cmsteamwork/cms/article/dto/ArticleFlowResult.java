package com.cmsteamwork.cms.article.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.cmsteamwork.cms.article.enums.ArticleAction;
import com.cmsteamwork.cms.common.enums.ArticleStatus;

/**
 * 流程动作统一响应（submit / withdraw / reschedule，api-spec §5.5）。
 *
 * <p>三个端点都返回：
 * <pre>
 * {
 *   "id": 123,
 *   "status": "DRAFT",
 *   "action": "SUBMIT",
 *   "message": "success",
 *   "audit_trail_id": 456
 * }
 * </pre>
 * 与 api-spec §4.1 的通用响应风格对齐，方便前端统一处理。
 */
public record ArticleFlowResult(
        long id,
        ArticleStatus status,
        ArticleAction action,
        String message,
        @JsonProperty("audit_trail_id")
        Long auditTrailId
) {
    public static ArticleFlowResult success(long id, ArticleStatus status, ArticleAction action) {
        return new ArticleFlowResult(id, status, action, "success", null);
    }

    public static ArticleFlowResult success(long id, ArticleStatus status, ArticleAction action,
                                            Long auditTrailId) {
        return new ArticleFlowResult(id, status, action, "success", auditTrailId);
    }
}
