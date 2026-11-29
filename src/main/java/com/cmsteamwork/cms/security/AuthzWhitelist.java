package com.cmsteamwork.cms.security;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.springframework.util.AntPathMatcher;

import java.util.List;

/**
 * 认证 / 授权的白名单（B 负责，SRS BR-RBAC-003、api-spec §3.4）。
 *
 * <p>BR-RBAC-003 的要求是：“每个后台接口必须声明所需权限点；只要求已认证的接口与匿名接口
 * 须<b>明确登记为例外</b>；既未声明权限点、也未登记为例外的后台接口，应用启动即失败。”
 * 这份清单就是那个“登记处”，由 {@code PermissionCoverageChecker} 在启动时核对。
 *
 * <p>两类例外的语义不同，不能混在一起：
 * <ul>
 *   <li>{@link #ANONYMOUS} —— <b>不需要登录</b>，因此也不进认证拦截器；</li>
 *   <li>{@link #LOGIN_ONLY} —— <b>需要登录</b>，但不需要任何权限点（登出、当前用户）。</li>
 * </ul>
 */
public final class AuthzWhitelist {

    /**
     * 匿名入口。与 SRS FR-AUTH-004 的枚举逐条对应，另加一个 M0 冒烟接口。
     *
     * <p>{@code /api/media/**} 是“可选认证”出口：媒体请求匿名可达，
     * 有合法会话时识别身份，任何情况下都不返回 401（architecture.md §5.4、FR-MEDIA-002）。
     * 它的判权在 E 的 {@code MediaAccessPolicy} 里，不经过权限闸，拒绝一律 404。
     */
    private static final List<String> ANONYMOUS = List.of(
            "/api/auth/csrf",
            "/api/auth/register",
            "/api/auth/login",
            "/api/public/**",
            "/api/media/**",
            // M0 冒烟接口，进入 M1 前删除（team-division.md §2.4）
            "/api/health");

    /** 只需登录、不需要权限点的入口。 */
    private static final List<String> LOGIN_ONLY = List.of(
            "/api/auth/logout",
            "/api/auth/me");

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private AuthzWhitelist() {
    }

    /** 认证拦截器要排除的路径（匿名入口）。 */
    public static String[] anonymousPatterns() {
        return ANONYMOUS.toArray(String[]::new);
    }

    /** 是否是登记过的例外（匿名或仅需登录）。 */
    public static boolean isExempt(String handlerPattern) {
        return matchesAny(ANONYMOUS, handlerPattern) || matchesAny(LOGIN_ONLY, handlerPattern);
    }

    public static boolean isAnonymous(String handlerPattern) {
        return matchesAny(ANONYMOUS, handlerPattern);
    }

    private static boolean matchesAny(List<String> patterns, String handlerPattern) {
        for (String pattern : patterns) {
            if (MATCHER.match(pattern, handlerPattern) || pattern.equals(handlerPattern)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 权限闸失败的统一响应（SRS §4.4、INV-09）：与“资源不存在”逐字节一致。
     * 刻意做成静态方法，让“权限不足返回 404”在全代码库只有一种写法。
     */
    public static ApiException denial() {
        return new ApiException(ErrorCode.NOT_FOUND);
    }
}
