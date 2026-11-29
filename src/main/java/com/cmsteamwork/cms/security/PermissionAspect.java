package com.cmsteamwork.cms.security;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.PermissionCode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 权限闸（B 负责，SRS §4.4、BR-RBAC-003/004，architecture.md §5.2）。
 *
 * <p>这是三道闸门里的第一道：<b>“你的角色有这个接口声明的权限点吗”</b>。
 * 它包在 Controller 方法上（CGLIB 代理），所以判定发生在业务代码之前、参数绑定之后。
 *
 * <p>三个关键决定：
 * <ol>
 *   <li><b>失败返回 404 而不是 403</b>：与归属闸失败、资源不存在三者响应逐字节一致（INV-09）。
 *       403 在本项目里只用于 CSRF。</li>
 *   <li><b>{@code @Order(2)}，在操作日志切面（{@code @Order(1)}）之内</b>：日志切面在最外层，
 *       权限失败也会留下一条失败日志；如果顺序反了，权限失败时日志切面根本不会执行（arch §5.2）。</li>
 *   <li><b>这里只判权限点，不判归属、不判状态</b>：归属由 F 的 scope + MP 拦截器负责（404），
 *       状态由各 Service 负责（409）。三道闸门互相独立，任一道不过即整体拒绝。</li>
 * </ol>
 */
@Aspect
@Component
@Order(2)
public class PermissionAspect {

    private static final Logger log = LoggerFactory.getLogger(PermissionAspect.class);

    private final PermissionService permissionService;

    public PermissionAspect(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Around("@annotation(requiresPermission)")
    public Object checkPermission(ProceedingJoinPoint joinPoint, RequiresPermission requiresPermission)
            throws Throwable {
        CurrentUser currentUser = CurrentUserHolder.get();
        if (currentUser == null) {
            // 拦截器已经拦住未登录请求；走到这里说明拦截器顺序或白名单配错了
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }

        PermissionCode required;
        try {
            required = PermissionCode.from(requiresPermission.value());
        } catch (IllegalArgumentException ex) {
            // 注解写错字是代码缺陷，不是用户输入问题；启动检查本应提前拦住
            throw new IllegalStateException("未知的权限点代码：" + requiresPermission.value(), ex);
        }

        if (!permissionService.hasPermission(currentUser, required)) {
            log.debug("权限闸拒绝：userId={} role={} 缺少权限点={}",
                    currentUser.userId(), currentUser.role(), required.code());
            // 404，与“资源不存在”完全一致，不暴露是权限不足（SRS §4.4）
            throw AuthzWhitelist.denial();
        }

        return joinPoint.proceed();
    }
}
