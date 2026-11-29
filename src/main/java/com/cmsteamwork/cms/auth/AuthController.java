package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.auth.dto.CsrfView;
import com.cmsteamwork.cms.auth.dto.LoginRequest;
import com.cmsteamwork.cms.auth.dto.LoginResult;
import com.cmsteamwork.cms.auth.dto.MeView;
import com.cmsteamwork.cms.auth.dto.RegisterRequest;
import com.cmsteamwork.cms.auth.dto.UserView;
import com.cmsteamwork.cms.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口 #1～#5（B 负责，api-spec §5.1～§5.5）。
 *
 * <p><b>本类的方法都没有 {@code @RequiresPermission}，这是有意的</b>：
 * <ul>
 *   <li>#1 / #2 / #3 是匿名入口；</li>
 *   <li>#4 / #5 只要求“已登录”，不要求任何权限点。</li>
 * </ul>
 * 这五个方法都登记在 {@code AuthzWhitelist} 里，所以 {@code PermissionCoverageChecker}
 * 启动时不会把它们当成“漏声明权限点”的接口。
 *
 * <p>写接口（#2 注册、#4 登出）需要 CSRF 令牌，由 {@code CsrfInterceptor} 校验，不在方法里判。
 *
 * <p><b>TODO(H)</b>：按 architecture.md §5.7 与 api-spec §17，#3 登录与 #4 登出要加
 * {@code @OperationLog}，登录失败的那一条不记登录名（BR-OPLOG-003）。
 * 该注解由 H 定义，等 H 的 PR 合并后在这里补上。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * #1 下发 CSRF 令牌。匿名可调用；没有会话时建立匿名会话以绑定令牌。
     * 会话绑定令牌，不下发可读的 CSRF Cookie（api-spec §2.2）。
     */
    @GetMapping("/csrf")
    public ApiResponse<CsrfView> csrf(HttpServletRequest request) {
        return ApiResponse.ok(authService.issueCsrfToken(request));
    }

    /**
     * #2 注册内容编辑账号。只能创建 EDITOR，成功即启用；<b>不建立会话</b>，之后必须登录。
     * 成功返回 {@code 201}（api-spec §5.2）。
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserView> register(@RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    /**
     * #3 登录。成功返回 {@code 200} + 新的 {@code JSESSIONID}（会话标识已更换）。
     * 失败统一 {@code 401 40101}，四种失败原因响应完全相同。
     */
    @PostMapping("/login")
    public ApiResponse<LoginResult> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        return ApiResponse.ok(authService.login(request, httpRequest));
    }

    /**
     * #4 登出。销毁当前会话并清除 Cookie；同一账号的其他会话不受影响。
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(request, response);
        return ApiResponse.ok();
    }

    /**
     * #5 当前用户。返回角色、账号状态与权限点清单，前端据此显示菜单（FR-AUTH-005）。
     */
    @GetMapping("/me")
    public ApiResponse<MeView> me() {
        return ApiResponse.ok(authService.currentUser());
    }
}
