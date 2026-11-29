package com.cmsteamwork.cms.auth.dto;

/**
 * 登录成功的 {@code data}（api-spec §5.3）：{@code {"user": {...}}}。
 *
 * <p>外面多包一层 {@code user} 而不是直接返回用户对象，是为了留出以后追加会话相关字段的位置
 * （例如权限摘要），同时不改变已有字段的层级。
 */
public record LoginResult(UserView user) {
}
