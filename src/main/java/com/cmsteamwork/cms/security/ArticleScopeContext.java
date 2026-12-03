package com.cmsteamwork.cms.security;

/**
 * 本次请求的文章可见范围（<b>归属 F</b>，architecture.md §5.3 第一层）。
 *
 * <p>{@link #set(ArticleScope)} 刻意<b>不写 public</b>：只有同包的
 * {@link ArticleScopeBinder} 能设置，别的包连调用的语法都写不出来。
 * 「提升可见范围」因此不是一条需要评审的约定，而是类型系统里不存在的操作。
 *
 * <p>清理点同样只有 {@code ArticleScopeBinder#afterCompletion}：线程会被复用，
 * 漏清理会让下一个请求带着上一个请求的 scope（与 {@code CurrentUserHolder} 同理）。
 */
public final class ArticleScopeContext {

    private static final ThreadLocal<ArticleScope> HOLDER = new ThreadLocal<>();

    private ArticleScopeContext() {
    }

    /** 只允许 {@link ArticleScopeBinder} 调用（包级私有）。 */
    static void set(ArticleScope scope) {
        HOLDER.set(scope);
    }

    /** 当前请求的 scope；不在 HTTP 请求线程（如定时任务）上时为 {@code null}。 */
    public static ArticleScope current() {
        return HOLDER.get();
    }

    static void clear() {
        HOLDER.remove();
    }
}
