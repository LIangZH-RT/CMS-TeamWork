package com.cmsteamwork.cms.security;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 归属 scope 的唯一设置点（<b>归属 F</b>，architecture.md §5.3 第一层、SRS BR-ISO-001～004）。
 *
 * <p>执行顺序必须在认证（401）与 CSRF（403）之后：只有确认了「是谁」，才能推导出
 * 「能看谁的文章」（{@code WebMvcConfig} 里注册为 order = 2）。
 *
 * <p>映射规则（arch §5.3 表格）：
 * <table border="1">
 *   <tr><th>请求</th><th>scope</th></tr>
 *   <tr><td>{@code /api/public/**}</td><td>{@link ArticleScope#PUBLIC}</td></tr>
 *   <tr><td>其余 {@code /api/**}，持有 {@code article:read:all} 的管理员</td><td>{@link ArticleScope#ALL}</td></tr>
 *   <tr><td>其余 {@code /api/**}，内容编辑</td><td>{@code OWNER(userId)}</td></tr>
 * </table>
 *
 * <p><b>媒体出口 {@code /api/media/**} 是唯一的显式例外：scope 固定为 ALL。</b>
 * 原因：媒体出口是匿名可达的（api-spec §1.1），判权在 E 的 {@code MediaAccessPolicy} 里，
 * 要按「文章状态 + 是否归属编辑」逐条判定（arch §5.4）。如果这里把编辑限制成 OWNER，
 * 已登录的编辑读不到别人已发布文章的封面图，而匿名访客反而能读到——同一份文件
 * 出现两个相反结论。媒体接口不返回任何文章内容，只返回文件字节，因此放开 scope
 * 不扩大文章内容的可见面；判权仍由 {@code MediaAccessPolicy} 独自承担。
 *
 * <p>匿名请求（媒体出口、公开接口之外的未登录请求会被认证拦截器先挡掉）按 PUBLIC 处理，
 * 即「最保守的可见范围」。
 */
@Component
public class ArticleScopeBinder implements HandlerInterceptor {

    private final PermissionService permissionService;

    public ArticleScopeBinder(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        ArticleScopeContext.set(resolve(request));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 线程会被复用，必须清理（同 AuthInterceptor#afterCompletion）
        ArticleScopeContext.clear();
    }

    private ArticleScope resolve(HttpServletRequest request) {
        String path = pathWithinApplication(request);
        if (path.startsWith("/api/public/")) {
            return ArticleScope.PUBLIC;
        }
        if (path.startsWith("/api/media/")) {
            // 判权在 MediaAccessPolicy，见类注释
            return ArticleScope.ALL;
        }

        CurrentUser currentUser = CurrentUserHolder.get();
        if (currentUser == null) {
            return ArticleScope.PUBLIC;
        }
        if (permissionService.hasPermission(currentUser, PermissionCode.ARTICLE_READ_ALL)) {
            return ArticleScope.ALL;
        }
        return ArticleScope.owner(currentUser.userId());
    }

    private String pathWithinApplication(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
