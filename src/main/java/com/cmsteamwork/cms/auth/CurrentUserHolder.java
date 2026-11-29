package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;

/**
 * 当前用户的 ThreadLocal 容器（B 负责，architecture.md §5.1、§5.3）。
 *
 * <p>写入点只有 {@code AuthInterceptor#preHandle}，清理点只有
 * {@code AuthInterceptor#afterCompletion}。线程池复用线程时如果漏了清理，
 * 下一个请求就会带着上一个用户的身份跑——这是本类必须严格成对使用的原因。
 *
 * <p>F 的归属 scope、H 的操作日志切面都从这里取当前用户，<b>不要</b>各自再查一次 {@code user} 表。
 */
public final class CurrentUserHolder {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private CurrentUserHolder() {
    }

    public static void set(CurrentUser currentUser) {
        HOLDER.set(currentUser);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    /** 取当前用户，取不到即视为未认证（401）。 */
    public static CurrentUser require() {
        CurrentUser currentUser = HOLDER.get();
        if (currentUser == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
        return currentUser;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
