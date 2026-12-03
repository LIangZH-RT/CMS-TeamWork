package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import com.cmsteamwork.cms.security.PermissionService;
import org.springframework.stereotype.Component;

/**
 * 读查询的归属作用域（<b>归属 C 的临时适配</b>，architecture.md §5.3）。
 *
 * <p><b>为什么这里有一份自己的 scope 实现：</b>arch §5.3 设计的 {@code ArticleScopeBinder} +
 * {@code ArticleOwnershipInterceptor} 由 F 负责，尚未合入（{@code security/} 下只有权限切面）。
 * 文章列表 / 详情 / 计数三条读路径没有归属条件就无法通过 SRS §9.1 第 2 条，所以在自己的包里
 * 先按同一语义落一个最小实现：
 * <ul>
 *   <li>持有 {@code article:read:all}（管理员）→ {@link Viewer#readAll()}，不加归属条件；</li>
 *   <li>其余（内容编辑）→ 强制附加 {@code author_id = 当前用户}。</li>
 * </ul>
 * 判定依据只有权限集（每请求从库加载，BR-RBAC-005），不接受任何请求参数，因此和
 * {@code ArticleScopeBinder} 的推导结果一致。<b>F 的拦截器合入后本类应删除</b>，
 * 届时显式条件与拦截器追加的条件取交集，结果仍然正确，不会出现越权窗口。
 *
 * <p>写路径不使用本类：写操作一律要求 {@code author_id = 当前用户}（{@link ArticleRepository}），
 * 管理员没有任何内容写入口（BR-007、INV-03）。
 */
@Component
public class ArticleScopeResolver {

    private final PermissionService permissionService;

    public ArticleScopeResolver(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    /** 当前请求的可见范围。未登录会在 {@link CurrentUserHolder#require()} 处抛 401。 */
    public Viewer current() {
        CurrentUser user = CurrentUserHolder.require();
        boolean readAll = permissionService.hasPermission(user, PermissionCode.ARTICLE_READ_ALL);
        return new Viewer(user.userId(), readAll);
    }

    /**
     * @param userId   当前账号
     * @param readAll  {@code true} = 可见全部文章（管理员）；{@code false} = 仅本人
     */
    public record Viewer(long userId, boolean readAll) {

        /** 供 SQL 使用的归属条件：{@code null} 表示不限制。 */
        public Long ownerFilter() {
            return readAll ? null : userId;
        }

        public boolean isOwner(long authorId) {
            return authorId == userId;
        }
    }
}
