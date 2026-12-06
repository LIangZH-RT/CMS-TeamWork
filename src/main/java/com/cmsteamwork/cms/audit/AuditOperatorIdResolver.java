package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.aop.OperatorIdResolver;
import org.springframework.stereotype.Component;

/**
 * {@link OperatorIdResolver} 的适配（<b>归属 H</b>）。
 *
 * <p>依赖方向：{@code audit/} → {@code auth/}；{@code common/aop/} 只认识自己的接口，
 * 不 import 任何业务包（architecture §3.1）。
 *
 * <p>必须在<b>请求线程</b>里取值：{@code CurrentUserHolder} 是 ThreadLocal，
 * 异步线程里没有请求上下文。切面在派发到线程池之前就已经调用本类。
 */
// H：把 auth 的当前用户适配给 common/aop，这样切面不用反过来依赖业务包。
@Component
public class AuditOperatorIdResolver implements OperatorIdResolver {

    @Override
    public Long currentOperatorId() {
        CurrentUser currentUser = CurrentUserHolder.get();
        return currentUser == null ? null : currentUser.userId();
    }
}
