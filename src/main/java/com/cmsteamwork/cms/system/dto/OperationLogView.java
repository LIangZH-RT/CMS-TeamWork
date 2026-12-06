package com.cmsteamwork.cms.system.dto;

import com.cmsteamwork.cms.common.enums.OplogModule;

import java.time.LocalDateTime;

/**
 * 系统操作日志视图（api-spec §4.17 {@code OperationLog}，<b>归属 H</b>，#44）。
 *
 * <p>只读；不含请求体、密码、登录失败时尝试的登录名（BR-OPLOG-003）。
 * {@code operator} 为 {@code null} 表示匿名操作（登录失败、注册）。
 */
// H：#44 返回的操作日志对象，字段按 api-spec §4.17。
public record OperationLogView(long id,
                               OperatorBriefView operator,
                               OplogModule module,
                               String operation,
                               String targetType,
                               Long targetId,
                               String httpMethod,
                               String requestUri,
                               String clientIp,
                               boolean success,
                               Integer errorCode,
                               int durationMs,
                               LocalDateTime createdAt) {
}
