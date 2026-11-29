package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.AccountStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Clock;

/**
 * 认证拦截器（B 负责，FR-AUTH-004、SRS §4.1.2、architecture.md §5.1）。
 *
 * <p><b>只判“是否已登录”，不判任何角色或权限</b>（决策 D2）：授权全部交给
 * {@code PermissionAspect}，避免两套授权并存、口径分叉。
 *
 * <p>每个请求做四件事，顺序固定：
 * <ol>
 *   <li>没有会话 / 会话里没有 {@code LOGIN_USER_ID} → 401；</li>
 *   <li>{@code LOGIN_AT} 距今超过 12 小时（绝对有效期）→ 销毁会话并 401；</li>
 *   <li>按 {@code user_id} 查一次账号：查不到或 {@code DISABLED} → 销毁会话并 401。
 *       这一步就是“停用账号在下一次请求即生效”的实现（BR-USER-001），
 *       G 的用户管理因此<b>不需要</b>维护会话登记表、也不需要去找出并销毁对方会话；</li>
 *   <li>把 {@link CurrentUser} 放进 {@link CurrentUserHolder}，并在 {@code afterCompletion} 清理。</li>
 * </ol>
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
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }

        Object userIdAttribute = session.getAttribute(AuthSession.USER_ID);
        Object loginAtAttribute = session.getAttribute(AuthSession.LOGIN_AT);
        if (!(userIdAttribute instanceof Long userId) || !(loginAtAttribute instanceof Long loginAtMillis)) {
            // 匿名会话（只为了拿 CSRF 令牌而建立）不具备访问后台接口的资格
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }

        long elapsedMillis = clock.millis() - loginAtMillis;
        if (elapsedMillis > absoluteTimeoutSeconds * 1000L) {
            invalidateQuietly(session);
            log.info("会话超过绝对有效期，已销毁 userId={}", userId);
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }

        CurrentUser currentUser = userAccountQuery.loadCurrentUser(userId);
        if (currentUser == null || currentUser.status() != AccountStatus.ENABLED) {
            invalidateQuietly(session);
            log.info("账号不存在或已停用，会话已销毁 userId={}", userId);
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }

        CurrentUserHolder.set(currentUser);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 必须清理：线程会被复用，漏清理会让下一个请求带着上一个用户的身份（越权）
        CurrentUserHolder.clear();
    }

    private void invalidateQuietly(HttpSession session) {
        try {
            session.invalidate();
        } catch (IllegalStateException alreadyInvalidated) {
            // 会话已经失效，忽略即可
        }
    }
}
