package com.cmsteamwork.cms.common.aop;

import java.time.LocalDateTime;

/**
 * 一条待写入的系统操作日志（<b>归属 H</b>，api-spec §4.17、SRS §6.7）。
 *
 * <p>这是切面与异步写入器之间的不可变载体。字段只包含 BR-OPLOG-002 要求的内容：
 * 操作人、模块、操作类型、目标、请求方法与路径、客户端地址、成功与否、错误码、耗时、时间。
 * <b>不含请求体、密码或登录名</b>（BR-OPLOG-003）。
 *
 * @param operatorId 操作人账号 ID；匿名操作（登录失败、注册）为 {@code null}
 * @param module     模块代码（已通过 {@code OplogModule} 校验）
 * @param operation  操作类型，如 {@code ARTICLE_DELETE}
 * @param targetType 目标类型，可空
 * @param targetId   目标 ID，可空；{@code targetType} 为空时必须为 {@code null}
 * @param httpMethod 请求方法，只允许 POST / PUT / PATCH / DELETE
 * @param requestUri 请求路径，不含查询串
 * @param clientIp   客户端地址
 * @param success    业务是否成功
 * @param errorCode  失败时的业务错误码（api-spec §3.3）；成功时为 {@code null}
 * @param durationMs 耗时（毫秒）
 * @param createdAt  服务端时间（UTC）
 */
// H：切面组装好的一条操作日志，交给异步写入器落库。
public record OperationLogRecord(Long operatorId,
                                 String module,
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
