package com.cmsteamwork.cms.security;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.springframework.http.HttpMethod;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 认证 / 授权的白名单（B 负责，SRS BR-RBAC-003、api-spec §3.4）。
 *
 * <p>BR-RBAC-003 要求“每个后台接口必须声明所需权限点；只要求已认证的接口与匿名接口须
 * <b>明确登记为例外</b>；既未声明权限点、也未登记为例外的后台接口，应用启动即失败”。
 * 这份清单就是那个“登记处”，由 {@code PermissionCoverageChecker} 在启动时核对。
 *
 * <p><b>登记粒度是「HTTP 方法 + 精确路径」</b>，刻意不用 {@code /api/media/**} 这类通配：
 * 用通配的话，以后任何人在这两个目录下新增一个接口，都会同时绕过登录拦截和启动时的权限覆盖检查
 * ——那等于给未来留了一个默认免检的入口。写成精确路径后，新接口必须由作者自己来登记，
 * 否则应用启动就会失败并指出是哪个接口。
 *
 * <p>四类登记，语义不同，不能混在一起：
 * <ul>
 *   <li>{@link #ANONYMOUS} —— <b>不需要登录</b>，因此也不进认证拦截器；</li>
 *   <li>{@link #LOGIN_ONLY} —— <b>需要登录</b>，但不需要任何权限点（登出、当前用户）；</li>
 *   <li>{@link #OPTIONAL_AUTH} —— <b>可选认证</b>：有会话就识别身份、没有也放行，
 *       任何情况下都不返回 401（媒体出口 #29 / #43，api-spec §1.1、architecture.md §5.4）；</li>
 *   <li>其余 {@code /api/**} —— 必须登录，且必须声明 {@code @RequiresPermission}。</li>
 * </ul>
 */
public final class AuthzWhitelist {

    /**
     * 一条登记项：HTTP 方法 + MVC 处理器路径（与 {@code RequestMapping} 上写的字符串逐字相同）。
     */
    public record Route(HttpMethod method, String pattern) {

        public boolean matches(String requestMethod, String handlerPattern) {
            return method.name().equalsIgnoreCase(requestMethod) && pattern.equals(handlerPattern);
        }
    }

    /**
     * 匿名入口：不需要登录，也不经过权限闸。
     *
     * <p>前四条与 SRS FR-AUTH-004 的枚举一一对应；{@code /api/health} 是 M0 冒烟接口
     * （api-spec 将登记，不计入 44 个接口）；后两条是 api-spec #30 / #31 的公开读接口，
     * 由 A 落地后生效——现在就登记，是为了让 A 不必再改本类。
     */
    private static final List<Route> ANONYMOUS = List.of(
            new Route(HttpMethod.GET, "/api/auth/csrf"),
            new Route(HttpMethod.POST, "/api/auth/register"),
            new Route(HttpMethod.POST, "/api/auth/login"),
            new Route(HttpMethod.GET, "/api/health"),
            new Route(HttpMethod.GET, "/api/public/articles"),
            new Route(HttpMethod.GET, "/api/public/articles/{id}"));

    /** 只需登录、不需要权限点的入口。 */
    private static final List<Route> LOGIN_ONLY = List.of(
            new Route(HttpMethod.POST, "/api/auth/logout"),
            new Route(HttpMethod.GET, "/api/auth/me"));

    /**
     * 可选认证出口：媒体在线访问 #29 与下载 #43。
     *
     * <p>这两条必须由认证拦截器“识别但不强制”：否则作者预览自己草稿里的封面图／正文图／音频时
     * 会被 401 挡掉，而 api-spec §1.1 要求媒体出口匿名可达、可带会话。判权在 E 的
     * {@code MediaAccessPolicy} 里，拒绝一律 404，不返回 401，也不经过权限闸。
     */
    private static final List<Route> OPTIONAL_AUTH = List.of(
            new Route(HttpMethod.GET, "/api/media/{mediaId}"),
            new Route(HttpMethod.GET, "/api/media/{mediaId}/download"));

    private AuthzWhitelist() {
    }

    /**
     * 认证拦截器排除的路径（匿名入口）。
     *
     * <p>拦截器注册只能按路径、不能按方法，所以这里只给出路径；
     * 方法维度的精确判定在 {@link #isExempt(String, String)} 里做，供启动检查使用。
     * 对同一路径上的其它方法，由于没有对应的处理器，结果是 404 而不是 401，不构成放行。
     */
    public static String[] anonymousPathPatterns() {
        Set<String> patterns = new LinkedHashSet<>();
        for (Route route : ANONYMOUS) {
            patterns.add(route.pattern());
        }
        return patterns.toArray(String[]::new);
    }

    public static boolean isAnonymous(String httpMethod, String handlerPattern) {
        return anyMatch(ANONYMOUS, httpMethod, handlerPattern);
    }

    public static boolean isLoginOnly(String httpMethod, String handlerPattern) {
        return anyMatch(LOGIN_ONLY, httpMethod, handlerPattern);
    }

    public static boolean isOptionalAuth(String httpMethod, String handlerPattern) {
        return anyMatch(OPTIONAL_AUTH, httpMethod, handlerPattern);
    }

    /** 是否登记过的例外（匿名、仅需登录、可选认证）——启动检查用。 */
    public static boolean isExempt(String httpMethod, String handlerPattern) {
        return isAnonymous(httpMethod, handlerPattern)
                || isLoginOnly(httpMethod, handlerPattern)
                || isOptionalAuth(httpMethod, handlerPattern);
    }

    private static boolean anyMatch(List<Route> routes, String httpMethod, String handlerPattern) {
        if (httpMethod == null || handlerPattern == null) {
            return false;
        }
        for (Route route : routes) {
            if (route.matches(httpMethod, handlerPattern)) {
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
