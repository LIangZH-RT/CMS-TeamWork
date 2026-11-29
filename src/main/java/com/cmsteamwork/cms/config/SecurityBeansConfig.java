package com.cmsteamwork.cms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码哈希（B 负责，architecture.md §5.1 密码条、决策 T1）。
 *
 * <p>只引 {@code spring-security-crypto} 这一个 jar 的 {@link BCryptPasswordEncoder}，
 * <b>不引入</b> {@code spring-security-web} / {@code spring-security-config}：
 * 本项目认证与 CSRF 全部由自研拦截器实现，不引入 Spring Security 框架。
 *
 * <p>强度取 10：与迁移 V2 里初始管理员种子的 BCrypt 字面量同强度，
 * 这样种子口令与运行时注册的账号在库里是同一种存储形态（SRS §4.1.2：带盐单向哈希）。
 */
@Configuration
public class SecurityBeansConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }
}
