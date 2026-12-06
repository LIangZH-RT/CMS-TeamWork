package com.cmsteamwork.cms.common.aop;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 操作日志异步线程池（<b>归属 H</b>，architecture.md §5.7“@EnableAsync + 线程池 Bean”条）。
 *
 * <p>{@code @EnableAsync} 已由 {@code config/SchedulingConfig} 显式打开（没有 Spring Boot 自动配置）。
 * 这里只提供切面引用的命名线程池 {@code operationLogExecutor}。
 *
 * <p>容量小、可丢弃：操作日志是「尽力写入」的运维记录（BR-OPLOG-004），
 * 不能因为日志积压把请求线程拖住。丢弃只影响可观测性，不影响业务与留痕。
 */
// H：给操作日志单独一个线程池，避免和定时任务抢线程。
@Configuration
public class OperationLogAsyncConfig {

    @Bean(name = "operationLogExecutor")
    public ThreadPoolTaskExecutor operationLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("oplog-");
        // 队列满了就丢日志，优先保证业务请求不被日志拖住。
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(false);
        // 不在这里调用 initialize()：本 Bean 由 Spring 管理，afterPropertiesSet 会初始化一次，
        // 手动再初始化会重复创建线程池并泄漏前一个。
        return executor;
    }
}
