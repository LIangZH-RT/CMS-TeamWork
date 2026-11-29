package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.auth.dto.CsrfView;
import com.cmsteamwork.cms.auth.dto.LoginRequest;
import com.cmsteamwork.cms.auth.dto.LoginResult;
import com.cmsteamwork.cms.auth.dto.MeView;
import com.cmsteamwork.cms.auth.dto.RegisterRequest;
import com.cmsteamwork.cms.auth.dto.UserView;
import com.cmsteamwork.cms.auth.entity.RoleEntity;
import com.cmsteamwork.cms.auth.entity.User;
import com.cmsteamwork.cms.auth.mapper.RoleMapper;
import com.cmsteamwork.cms.auth.mapper.UserMapper;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.AccountStatus;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.common.enums.Role;
import com.cmsteamwork.cms.security.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 认证服务（B 负责，SRS §4.1.1、§4.1.2，FR-AUTH-001～004，api-spec §2、§5）。
 *
 * <p>本类只做“你是谁”，<b>不做</b>“你能不能做这件事”——后者全部归
 * {@code security} 包的权限闸（architecture.md §3.1：auth 不得判角色能不能做某件事）。
 *
 * <p>三处容易漏的安全细节，都在本类兑现：
 * <ol>
 *   <li><b>登录后更换会话标识</b>：{@code changeSessionId()}，防会话固定（SRS §4.1.2）；</li>
 *   <li><b>登录后轮换 CSRF 令牌</b>：登录前取得的令牌立即失效（api-spec §2.2 令牌轮换）；</li>
 *   <li><b>失败响应完全一致</b>：登录名不存在、密码错、账号被锁定、账号已停用四种情况
 *       都返回同一个 {@code 401 40101}，且不建立会话。</li>
 * </ol>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /**
     * 固定的哑哈希，使用与新账号相同的存储格式和 BCrypt 强度。
     *
     * <p>用途见 {@link #equalizeFailureTiming(String)}：登录名不存在或账号已停用时，
     * 也要真跑一次 BCrypt 比较，让失败路径的耗时与“密码错”一致。
     */
    private static final String DUMMY_BCRYPT_HASH =
            "$s1$10$sYx2/HwRuHcSHVR4hpn4we.kphu6zaTOvsXQ.HlcriwzR.3OCckaK";

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserAccountQuery userAccountQuery;
    private final CredentialPolicy credentialPolicy;
    private final LoginThrottleService loginThrottleService;
    private final CsrfTokenService csrfTokenService;
    private final PermissionService permissionService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String csrfHeaderName;

    public AuthService(UserMapper userMapper,
                       RoleMapper roleMapper,
                       UserAccountQuery userAccountQuery,
                       CredentialPolicy credentialPolicy,
                       LoginThrottleService loginThrottleService,
                       CsrfTokenService csrfTokenService,
                       PermissionService permissionService,
                       PasswordEncoder passwordEncoder,
                       Clock clock,
                       @Value("${cms.csrf.header-name:X-XSRF-TOKEN}") String csrfHeaderName) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userAccountQuery = userAccountQuery;
        this.credentialPolicy = credentialPolicy;
        this.loginThrottleService = loginThrottleService;
        this.csrfTokenService = csrfTokenService;
        this.permissionService = permissionService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.csrfHeaderName = csrfHeaderName;
    }

    // ------------------------------------------------------------------------------------
    // #1 GET /api/auth/csrf
    // ------------------------------------------------------------------------------------

    /**
     * 下发会话绑定的 CSRF 令牌。没有会话时<b>建一个匿名会话</b>，
     * 让匿名注册（#2）也能拿到令牌（SRS §4.1.2“匿名注册使用服务端在注册页下发的令牌”）。
     *
     * <p>已有令牌就复用：每次调用都换新令牌会让另一个标签页里的表单立刻失效。
     */
    public CsrfView issueCsrfToken(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        String token = (String) session.getAttribute(AuthSession.CSRF_TOKEN);
        if (token == null) {
            token = csrfTokenService.newToken();
            session.setAttribute(AuthSession.CSRF_TOKEN, token);
        }
        return new CsrfView(csrfHeaderName, token);
    }

    // ------------------------------------------------------------------------------------
    // #2 POST /api/auth/register
    // ------------------------------------------------------------------------------------

    /**
     * 注册内容编辑账号（FR-USER-001）。<b>只能创建 EDITOR</b>；注册不建立会话，之后必须登录
     * （SRS §4.1.1：注册成功只表示账号已启用）。
     *
     * <p>并发同名注册：唯一键 {@code uk_user_username} 兜底，撞键的一端映射为
     * {@code 409 USERNAME_TAKEN}（SRS §4.1.1“同一登录名并发注册只能有一个成功”）。
     */
    @Transactional
    public UserView register(RegisterRequest request) {
        String normalizedUsername = credentialPolicy.normalizeUsername(request.username());
        credentialPolicy.validateUsername(normalizedUsername);
        credentialPolicy.validatePassword(request.password());

        RoleEntity editorRole = roleMapper.selectOne(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<RoleEntity>lambdaQuery()
                        .eq(RoleEntity::getCode, Role.EDITOR));
        if (editorRole == null) {
            // 种子缺失属于部署错误，不是用户输入问题
            throw new IllegalStateException("角色种子缺失：role 表中没有 EDITOR 行，请检查 V1__rbac.sql 是否执行");
        }

        User user = new User();
        user.setUsername(normalizedUsername);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRoleId(editorRole.getId());
        user.setStatus(AccountStatus.ENABLED);

        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(ErrorCode.USERNAME_TAKEN);
        }
        log.info("注册内容编辑账号成功 userId={} username={}", user.getId(), normalizedUsername);
        return toView(user, editorRole);
    }

    // ------------------------------------------------------------------------------------
    // #3 POST /api/auth/login
    // ------------------------------------------------------------------------------------

    /**
     * 登录（FR-AUTH-001）。校验顺序刻意写成 SRS §2.3 的顺序：先格式（400），再锁定 / 凭据（401）。
     *
     * <p>为什么“账号已停用”也走失败分支并计一次失败：如果停用账号返回一个不同的响应，
     * 攻击者就能用它来枚举“这个账号存在且曾被停用”。BR-USER-001 要求统一 401。
     */
    public LoginResult login(LoginRequest request, HttpServletRequest httpRequest) {
        String normalizedUsername = credentialPolicy.normalizeUsername(request.username());
        credentialPolicy.validateUsername(normalizedUsername);
        credentialPolicy.validatePassword(request.password());

        if (loginThrottleService.isLocked(normalizedUsername)) {
            // 锁定期间即使密码正确也拒绝，且响应与普通失败一致（SRS §4.1.2）
            equalizeFailureTiming(request.password());
            log.warn("登录被拒：登录名处于锁定窗口内 username={}", normalizedUsername);
            throw new ApiException(ErrorCode.LOGIN_FAILED);
        }

        User user = userAccountQuery.findByNormalizedUsername(normalizedUsername);
        if (user == null) {
            // 登录名不存在也跑一次 BCrypt：否则耗时会暴露“这个账号不存在”
            equalizeFailureTiming(request.password());
            loginThrottleService.recordFailure(normalizedUsername);
            throw new ApiException(ErrorCode.LOGIN_FAILED);
        }
        if (user.getStatus() != AccountStatus.ENABLED) {
            // 已停用同理，不能比“密码错”快
            equalizeFailureTiming(request.password());
            loginThrottleService.recordFailure(normalizedUsername);
            throw new ApiException(ErrorCode.LOGIN_FAILED);
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginThrottleService.recordFailure(normalizedUsername);
            throw new ApiException(ErrorCode.LOGIN_FAILED);
        }

        loginThrottleService.clear(normalizedUsername);
        establishSession(httpRequest, user);

        RoleEntity role = userAccountQuery.findRole(user.getRoleId());
        log.info("登录成功 userId={} username={}", user.getId(), normalizedUsername);
        return new LoginResult(toView(user, role));
    }

    /**
     * 抹平失败路径的耗时差异（防账号枚举的侧信道）。
     *
     * <p>问题：登录名不存在或账号已停用时，代码原本直接返回、<b>不执行 BCrypt</b>；
     * 而存在的账号会跑一次 BCrypt（强度 10，约 75 ms），不存在的只要几毫秒。
     * 两条路径的响应体虽然一样，<b>耗时差了约 10 倍</b>，攻击者据此就能枚举账号，
     * 这与 SRS §4.1.2“四种情况响应内容保持一致”的目标相矛盾。
     *
     * <p>做法：这些分支也拿一个固定的哑哈希跑一次 {@link PasswordEncoder#matches}，
     * 把耗时拉到同一量级；比较结果<b>刻意丢弃</b>，因为这类请求本来就不该通过。
     */
    private void equalizeFailureTiming(String rawPassword) {
        passwordEncoder.matches(rawPassword, DUMMY_BCRYPT_HASH);
    }

    /**
     * 建立会话。两步都不能省：
     * <ol>
     *   <li>{@code changeSessionId()}：会话固定防护，登录前拿到的标识立即失效；</li>
     *   <li>重新生成 {@code CSRF_TOKEN}：登录前的令牌随旧会话标识一起作废。</li>
     * </ol>
     */
    private void establishSession(HttpServletRequest httpRequest, User user) {
        HttpSession session = httpRequest.getSession(true);
        httpRequest.changeSessionId();
        session.setAttribute(AuthSession.USER_ID, user.getId());
        session.setAttribute(AuthSession.LOGIN_AT, clock.millis());
        session.setAttribute(AuthSession.CSRF_TOKEN, csrfTokenService.newToken());
    }

    // ------------------------------------------------------------------------------------
    // #4 POST /api/auth/logout
    // ------------------------------------------------------------------------------------

    /**
     * 登出（FR-AUTH-002）：服务端销毁<b>当前</b>会话，并用 {@code Max-Age=0} 清掉 Cookie。
     * 同一账号的其他会话不受影响（SRS §4.1.2 并发会话）。
     */
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        jakarta.servlet.http.Cookie cookie = new jakarta.servlet.http.Cookie(AuthSession.SESSION_COOKIE, "");
        cookie.setPath("/");
        cookie.setMaxAge(0);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
    }

    // ------------------------------------------------------------------------------------
    // #5 GET /api/auth/me
    // ------------------------------------------------------------------------------------

    /**
     * 当前用户与权限点（FR-AUTH-005、BR-RBAC-005）。
     *
     * <p>用户信息<b>重新读库</b>而不是取会话快照：角色被改、账号被停用都要在下一次调用就反映出来。
     * 权限集由 {@link PermissionService} 按本次请求的 {@code role_id} 查一次。
     */
    public MeView currentUser() {
        CurrentUser currentUser = CurrentUserHolder.require();
        User user = userAccountQuery.findProfileById(currentUser.userId());
        if (user == null) {
            // 拦截器已经查过一次，走到这里说明期间账号被删；按未认证处理
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
        RoleEntity role = userAccountQuery.findRole(user.getRoleId());
        List<String> permissions = permissionService.permissionCodes(currentUser).stream()
                .map(PermissionCode::code)
                .sorted()
                .toList();
        return new MeView(
                user.getId(),
                user.getUsername(),
                role.getCode(),
                role.getName(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                permissions);
    }

    private UserView toView(User user, RoleEntity role) {
        String roleName = role == null ? null : role.getName();
        Role roleCode = role == null ? null : role.getCode();
        LocalDateTime createdAt = user.getCreatedAt();
        LocalDateTime updatedAt = user.getUpdatedAt();
        return new UserView(user.getId(), user.getUsername(), roleCode, roleName,
                user.getStatus(), createdAt, updatedAt);
    }
}
