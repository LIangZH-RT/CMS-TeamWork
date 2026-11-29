package com.cmsteamwork.cms.config;

import com.cmsteamwork.cms.auth.CmsPasswordEncoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码哈希（B 负责，architecture.md §5.1 密码条、决策 T1）。
 *
 * <p>注册、登录与登录失败分支共用 {@link CmsPasswordEncoder}，底层使用
 * {@code spring-security-crypto} 的 BCrypt。
 */
@Configuration
public class SecurityBeansConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new CmsPasswordEncoder();
    }
}
