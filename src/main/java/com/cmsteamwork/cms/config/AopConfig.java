package com.cmsteamwork.cms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

/**
 * AOP 装配（B 负责，architecture.md §2.10“配置类”条、§5.2）。
 *
 * <p>没有 Spring Boot 时 {@code @Aspect} 不会自动生效，
 * {@code @EnableAspectJAutoProxy} 必须显式声明，否则权限闸（{@code PermissionAspect}）
 * 与操作日志切面看起来注册了、实际一次都不执行（team-division.md R18）。
 *
 * <p>{@code proxyTargetClass = true}：Controller 没有接口，必须用 CGLIB 代理；
 * 这也让 {@code PermissionCoverageChecker} 可以用 {@code AopUtils.isAopProxy}
 * 在启动时断言“Controller 真的被代理了”。
 */
@Configuration
@EnableAspectJAutoProxy(proxyTargetClass = true)
public class AopConfig {
}
