package com.cmsteamwork.cms.media;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 媒体定时任务的专用调度器（E 负责，本包内声明）。
 *
 * <p>{@code SchedulingConfig} 只打开了 {@code @EnableScheduling}，没有声明 {@link TaskScheduler} Bean，
 * 于是所有 {@code @Scheduled} 共用 Spring 的默认单线程调度器：{@code AutoPublishTask}
 * （{@code cms.publish.scan-interval}=15s）一轮没跑完时，{@code MediaCleanupTask} 的轮次会排在它后面，
 * BR-MEDIA-004 的「60 秒内完成清理」就没有结构保证。
 *
 * <p>放在 {@code media/} 而不是改 B 的 {@code config/SchedulingConfig}：对方包的改动需所有权人批准
 * （{@code module-boundaries.md} §3.4），而这里只是给本模块自己的 {@code @Scheduled} 指定调度器。
 */
@Configuration
public class MediaSchedulingConfig {

    /** 两个媒体任务各占一个线程：清理与重试互不阻塞，也都不跟到期发布抢线程。 */
    @Bean("mediaTaskScheduler")
    public TaskScheduler mediaTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("media-task-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        return scheduler;
    }
}
