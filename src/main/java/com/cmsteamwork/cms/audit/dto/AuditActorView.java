package com.cmsteamwork.cms.audit.dto;

import com.cmsteamwork.cms.common.enums.ActorType;

/**
 * 留痕操作人（api-spec §4.4 {@code Actor}，<b>归属 H</b>）。
 *
 * <p>用户主体带账号 ID 与登录名；系统主体两项都为 {@code null}（BR-AUDIT-004）。
 * 字段名与 openapi 的 {@code type / id / username} 一致，由 Jackson 统一输出 snake_case。
 */
// H：留痕操作人，用户带 id/username，系统两者都为 null。
public record AuditActorView(ActorType type, Long id, String username) {
}
