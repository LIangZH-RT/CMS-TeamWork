package com.cmsteamwork.cms.security;

import com.cmsteamwork.cms.common.enums.PermissionCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 启动时的权限覆盖检查（B 负责，SRS BR-RBAC-003，architecture.md §5.2 结构保证 2）。
 *
 * <p>解决的问题：AOP 做权限闸最怕两件事，而且<b>都不会报错</b>——
 * <ol>
 *   <li>某个新接口忘了写 {@code @RequiresPermission}，于是它对全体已登录用户开放；</li>
 *   <li>{@code @EnableAspectJAutoProxy} 漏配或用错容器，切面一次都不执行，
 *       所有接口都成了“无权限校验”，但测试看起来一切正常。</li>
 * </ol>
 * 这两件事都在<b>部署时</b>变成启动失败，而不是等到验收时才被发现（team-division.md R18）。
 *
 * <p>为什么用 {@link ContextRefreshedEvent} 而不是 Boot 的 {@code ApplicationRunner}：
 * 本项目不用 Spring Boot（决策 T1、T7），容器刷新完成事件是这里唯一可用的“启动后”钩子。
 */
@Component
public class PermissionCoverageChecker implements ApplicationListener<ContextRefreshedEvent> {

    private static final Logger log = LoggerFactory.getLogger(PermissionCoverageChecker.class);

    private static final String API_PREFIX = "/api/";

    private volatile boolean checked;

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        if (checked) {
            return;
        }
        ApplicationContext context = event.getApplicationContext();
        // 只有根容器做一次检查；本项目的配置里没有父容器，这里是防御性判断
        if (context.getParent() != null) {
            return;
        }
        checked = true;

        RequestMappingHandlerMapping handlerMapping =
                context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        Map<RequestMappingInfo, HandlerMethod> handlers = handlerMapping.getHandlerMethods();

        List<String> problems = new ArrayList<>();
        int permissionedCount = 0;
        int exemptCount = 0;

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlers.entrySet()) {
            HandlerMethod handlerMethod = entry.getValue();
            RequestMappingInfo mappingInfo = entry.getKey();
            // 白名单按「方法 + 精确路径」登记，所以这里也要按方法逐个判定：
            // 同一个路径上只要有一个方法没登记成例外，就要求它声明权限点。
            Set<String> httpMethods = resolveHttpMethods(mappingInfo);
            for (String pattern : mappingInfo.getPatternValues()) {
                if (!pattern.startsWith(API_PREFIX)) {
                    continue;
                }
                boolean exempt = true;
                for (String httpMethod : httpMethods) {
                    if (!AuthzWhitelist.isExempt(httpMethod, pattern)) {
                        exempt = false;
                        break;
                    }
                }
                if (exempt) {
                    exemptCount++;
                    continue;
                }

                RequiresPermission annotation = AnnotatedElementUtils.findMergedAnnotation(
                        handlerMethod.getMethod(), RequiresPermission.class);
                if (annotation == null) {
                    problems.add("缺少 @RequiresPermission 且未登记在白名单：" + pattern
                            + " → " + describe(handlerMethod));
                    continue;
                }

                // 注解的权限点必须是真实存在的代码（写错字在这里失败，而不是运行期静默拒绝）
                try {
                    PermissionCode.from(annotation.value());
                } catch (IllegalArgumentException ex) {
                    problems.add("权限点代码不存在：" + annotation.value()
                            + " → " + describe(handlerMethod));
                }

                // 结构保证：Controller 必须真的被 AOP 代理，否则注解只是装饰
                Object controllerBean;
                try {
                    controllerBean = context.getBean(handlerMethod.getBeanType());
                } catch (RuntimeException ex) {
                    problems.add("无法取得 Controller Bean：" + describe(handlerMethod));
                    continue;
                }
                if (!AopUtils.isAopProxy(controllerBean)) {
                    problems.add("Controller 未被 AOP 代理（检查 @EnableAspectJAutoProxy 与容器配置）："
                            + describe(handlerMethod));
                }
                permissionedCount++;
            }
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException("权限覆盖检查失败，应用拒绝启动（SRS BR-RBAC-003）：\n  - "
                    + String.join("\n  - ", problems));
        }
        log.info("权限覆盖检查通过：声明权限点的映射 {} 个，白名单例外 {} 个", permissionedCount, exemptCount);
    }

    /**
     * 取该映射允许的 HTTP 方法。
     *
     * <p>没有限定方法的映射（{@code @RequestMapping} 不写 method）可以对任意方法生效，
     * 这里按“全部方法”处理——否则一个没写 method 的接口只要有一个方法登记成了例外，
     * 整条映射就会被误判为已登记。
     */
    private Set<String> resolveHttpMethods(RequestMappingInfo mappingInfo) {
        Set<RequestMethod> declared = mappingInfo.getMethodsCondition().getMethods();
        if (declared.isEmpty()) {
            return Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
        }
        Set<String> names = new LinkedHashSet<>();
        for (RequestMethod requestMethod : declared) {
            names.add(requestMethod.name());
        }
        return names;
    }

    private String describe(HandlerMethod handlerMethod) {
        return handlerMethod.getBeanType().getSimpleName() + "#" + handlerMethod.getMethod().getName();
    }
}
