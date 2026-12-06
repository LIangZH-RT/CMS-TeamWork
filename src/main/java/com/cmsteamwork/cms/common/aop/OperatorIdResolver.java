package com.cmsteamwork.cms.common.aop;

/**
 * 当前操作人的解析端口（<b>归属 H</b>）。
 *
 * <p>为什么要有这个接口：切面在 {@code common/aop/}，而「当前用户是谁」由
 * {@code auth/} 的 {@code CurrentUserHolder} 回答。若切面直接 import 它，
 * 就变成 {@code common} 依赖业务包，违反 architecture §3.1。
 *
 * <p>依赖方向因此是：{@code audit/}（H 的适配类）→ {@code common/aop/}（本接口）。
 * 切面只认识本接口，不认识 {@code auth/}。
 */
// H：common 到 auth 的端口，切面只认识这个接口，不认识 CurrentUserHolder。
public interface OperatorIdResolver {

    /**
     * 本次请求的操作人账号 ID。
     *
     * @return 未登录（匿名入口）时为 {@code null}
     */
    Long currentOperatorId();
}
