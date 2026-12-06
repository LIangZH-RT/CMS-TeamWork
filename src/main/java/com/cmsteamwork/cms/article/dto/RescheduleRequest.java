package com.cmsteamwork.cms.article.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * 改期请求体（#13 改期，api-spec §5.4）。
 *
 * <p>{@code scheduled_publish_time} 必须是未来时间（BR-SCHEDULE-001），
 * 由 Controller 的拦截器统一按 ISO 8601 解析并校验（ArticleFlowController）。
 */
public record RescheduleRequest(
        @JsonProperty("scheduled_publish_time")
        @NotNull(message = "预定发布时间不能为空")
        LocalDateTime scheduledPublishTime
) {
}
