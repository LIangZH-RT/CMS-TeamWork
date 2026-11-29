package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Locale;
import java.util.Set;

/**
 * CSRF 拦截器（B 负责，SRS §4.1.2、api-spec §2.2，决策 T2）。
 *
 * <p>规则：<b>除登录外</b>所有改变状态的请求（POST / PUT / PATCH / DELETE）都要校验
 * 会话绑定的令牌，包括<b>注册</b>与<b>登出</b>；令牌缺失或不匹配一律 {@code 403 CSRF_INVALID}，
 * 且不执行该操作。GET / HEAD / OPTIONS 不校验。
 *
 * <p>三个刻意的设计：
 * <ul>
 *   <li>登录<b>豁免</b>：登录前没有可信会话可被冒用，而登录请求本身仍要执行 SRS §4.1.1 的输入校验
 *       与失败限制；</li>
 *   <li>不使用 Spring Security 的 {@code CsrfFilter}：本项目不引入 Spring Security 框架；</li>
 *   <li>令牌只从请求头读（{@code X-XSRF-TOKEN}），不接受查询参数或表单字段——
 *       查询参数会进 Nginx / 代理日志，等于把令牌写进日志。</li>
 * </ul>
 */
@Component
public class CsrfInterceptor implements HandlerInterceptor {

    private static final Set<String> STATE_CHANGING_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final CsrfTokenService csrfTokenService;
    private final String headerName;

    public CsrfInterceptor(CsrfTokenService csrfTokenService,
                           @Value("${cms.csrf.header-name:X-XSRF-TOKEN}") String headerName) {
        this.csrfTokenService = csrfTokenService;
        this.headerName = headerName;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String method = request.getMethod().toUpperCase(Locale.ROOT);
        if (!STATE_CHANGING_METHODS.contains(method)) {
            return true;
        }

        String path = pathWithinApplication(request);
        if ("POST".equals(method) && "/api/auth/login".equals(path)) {
            // 登录不要求 CSRF（登录前无可被冒用的会话）
            return true;
        }

        HttpSession session = request.getSession(false);
        String expectedToken = session == null
                ? null
                : (String) session.getAttribute(AuthSession.CSRF_TOKEN);

        if (!csrfTokenService.matches(expectedToken, request.getHeader(headerName))) {
            // 403 只用于 CSRF，不属于三道闸门，也不涉及资源存在性（SRS §4.1.2）
            throw new ApiException(ErrorCode.CSRF_INVALID);
        }
        return true;
    }

    /** 去掉上下文路径，得到 {@code /api/...} 形式的路径（应用以 /cms 为上下文部署时必需）。 */
    private String pathWithinApplication(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
