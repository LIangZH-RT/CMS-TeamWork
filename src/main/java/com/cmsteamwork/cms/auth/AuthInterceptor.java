package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.security.AuthzWhitelist;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.time.Clock;

/**
 * 认证拦截器（B 负责，FR-AUTH-004、SRS §4.1.2、architecture.md §5.1）。
 *
 * <p><b>只判“是否已登录”，不判任何角色或权限</b>（决策 D2）：授权全部交给
 * {@code PermissionAspect}，避免两套授权并存、口径分叉。
 *
 * <p>两种模式，由白名单按「方法 + 精确路径」决定（{@link AuthzWhitelist#isOptionalAuth}）：
 * <ul>
 *   <li><b>必需认证</b>（默认）：无会话 / 无 {@code LOGIN_USER_ID} → 401；
 *       超过 12 小时绝对有效期 → 销毁会话并 401；账号不存在或已停用 → 销毁会话并 401；</li>
 *   <li><b>可选认证</b>（媒体出口 #29 / #43）：会话有效就识别身份，没有会话或已失效就按匿名放行，
 *       <b>任何情况下都不返回 401</b>。这一条是为了让作者能预览自己草稿里的封面图／正文图／音频
 *       （api-spec §1.1、architecture.md §5.4）；真正的判权在 E 的 {@code MediaAccessPolicy}。</li>
 * </ul>
 *
 * <p>必需认证模式下，第三步“按 {@code user_id} 查一次账号状态与角色”同时是
 * “停用账号在下一次请求即生效”的实现（BR-USER-001）：G 的用户管理因此<b>不需要</b>
 * 维护会话登记表、也不需要去找出并销毁对方会话。
 *
 * <p>查询只取 {@code id / role_id / status} 三列，不碰 {@code password_hash}
 * ——认证路径没有任何地方需要口令哈希，多读一列就等于把它多暴露给日志与内存转储。
 *
 * <p>空闲 30 分钟由容器 {@code session-timeout} 负责（web.xml），本类只管绝对有效期。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuthInterceptor.class);

    private final UserAccountQuery userAccountQuery;
    private final Clock clock;
    private final long absoluteTimeoutSeconds;

    public AuthInterceptor(UserAccountQuery userAccountQuery,
                           Clock clock,
                           @Value("${cms.session.absolute-timeout-seconds:43200}") long absoluteTimeoutSeconds) {
        this.userAccountQuery = userAccountQuery;
        this.clock = clock;
        this.absoluteTimeoutSeconds = absoluteTimeoutSeconds;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String handlerPattern = bestMatchingPattern(request);

        if (AuthzWhitelist.isOptionalAuth(request.getMethod(), handlerPattern)) {
            CurrentUser optionalUser = resolveSessionUser(request, false);
            if (optionalUser != null) {
                CurrentUserHolder.set(optionalUser);
            }
            return true;
        }

        CurrentUser requiredUser = resolveSessionUser(request, true);
        CurrentUserHolder.set(requiredUser);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 必须清理：线程会被复用，漏清理会让下一个请求带着上一个用户的身份（越权）
        CurrentUserHolder.clear();
    }

    /**
     * 从会话解析当前用户。
     *
     * @param strict {@code true} 表示必需认证（失败抛 401 并销毁会话）；
     *               {@code false} 表示可选认证（失败静默返回 {@code null}）
     * @return 已认证用户；可选认证模式下无法识别时为 {@code null}
     */
    private CurrentUser resolveSessionUser(HttpServletRequest request, boolean strict) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return unauthenticated(strict);
        }

        Object userIdAttribute = session.getAttribute(AuthSession.USER_ID);
        Object loginAtAttribute = session.getAttribute(AuthSession.LOGIN_AT);
        if (!(userIdAttribute instanceof Long userId) || !(loginAtAttribute instanceof Long loginAtMillis)) {
            // 匿名会话（只为了拿 CSRF 令牌而建立）不具备访问后台接口的资格
            return unauthenticated(strict);
        }

        long elapsedMillis = clock.millis() - loginAtMillis;
        if (elapsedMillis > absoluteTimeoutSeconds * 1000L) {
            invalidateQuietly(session);
            if (strict) {
                log.info("会话超过绝对有效期，已销毁 userId={}", userId);
            }
            return unauthenticated(strict);
        }

        CurrentUser currentUser = userAccountQuery.loadCurrentUser(userId);
        if (currentUser == null || currentUser.status() != AccountStatus.ENABLED) {
            invalidateQuietly(session);
            if (strict) {
                log.info("账号不存在或已停用，会话已销毁 userId={}", userId);
            }
            return unauthenticated(strict);
        }
        return currentUser;
    }

    /** 必需认证模式下抛 401；可选认证模式下静默返回 {@code null}。 */
    private CurrentUser unauthenticated(boolean strict) {
        if (strict) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
        return null;
    }

    /** 取得本次请求命中的处理器路径（如 {@code /api/media/{mediaId}}），拦截器执行时已由 MVC 写入。 */
    private String bestMatchingPattern(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern == null ? null : pattern.toString();
    }

    private void invalidateQuietly(HttpSession session) {
        if (session == null) {
            return;
        }
        try {
            session.invalidate();
        } catch (IllegalStateException alreadyInvalidated) {
            // 会话已经失效，忽略即可
        }
    }
}
