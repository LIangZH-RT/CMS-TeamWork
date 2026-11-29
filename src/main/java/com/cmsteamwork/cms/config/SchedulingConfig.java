package com.cmsteamwork.cms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 调度与异步（B 负责，architecture.md §2.10“配置类”条）。
 *
 * <p>没有 Spring Boot 的自动配置时，{@code @Scheduled} 与 {@code @Async} 都必须靠这两个注解显式打开，
 * 否则定时发布任务（FR-PUBLISH-002）与异步写操作日志（H 的 {@code OperationLogAspect}）
 * 会<b>静默不执行</b>——不报错，最容易漏（team-division.md R18）。
 */
@Configuration
@EnableScheduling
@EnableAsync
public class SchedulingConfig {
}
