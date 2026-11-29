package com.cmsteamwork.cms.auth;

/**
 * 会话属性名与 Cookie 名（B 负责，architecture.md §5.1“会话里存什么”条）。
 *
 * <p>会话里<b>只允许</b>这三个键：{@link #USER_ID}、{@link #LOGIN_AT}、{@link #CSRF_TOKEN}。
 * 角色、权限、账号状态一律不进会话（BR-RBAC-005），否则 #34 / #35 改完要等用户重新登录才生效。
 */
public final class AuthSession {

    /** 登录用户 ID（Long）。 */
    public static final String USER_ID = "LOGIN_USER_ID";
    /** 登录时刻（Long，epoch 毫秒，UTC）。用于 12 小时绝对有效期。 */
    public static final String LOGIN_AT = "LOGIN_AT";
    /** 会话绑定 CSRF 令牌（String）。 */
    public static final String CSRF_TOKEN = "CSRF_TOKEN";

    /** Servlet 规范固定的会话 Cookie 名。 */
    public static final String SESSION_COOKIE = "JSESSIONID";

    private AuthSession() {
    }
}
