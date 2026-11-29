package com.cmsteamwork.cms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneOffset;

/**
 * 可注入的时间源（B 负责）。
 *
 * <p>team-division.md §3.7 要求“写代码时要保证以后能补测试：时间源 {@code now} 由外部注入”。
 * 会话绝对有效期、登录锁定截止、自动填充的 {@code created_at} 都从这里取时间，
 * 将来补测试时换成 {@link Clock#fixed} 即可，不必改业务代码。
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock utcClock() {
        return Clock.system(ZoneOffset.UTC);
    }
}
