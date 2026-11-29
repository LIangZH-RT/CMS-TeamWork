package com.cmsteamwork.cms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;

/**
 * 应用根配置（B 负责，architecture.md §2.10）。
 *
 * <p>本项目<b>没有 main 方法</b>、<b>不用 Spring Boot</b>：入口是
 * {@code src/main/webapp/WEB-INF/web.xml} 里唯一的一个 {@code DispatcherServlet}，
 * 它的 {@code contextConfigLocation} 指向本类。
 *
 * <p><b>只用一个 Spring 容器</b>（决策 T7）：不配置 {@code ContextLoaderListener} 父容器。
 * 父子容器最常见的坑是切面、{@code @Transactional}、{@code @Async} 声明在一个容器、
 * 目标 Bean 在另一个容器，于是静默失效——那会直接让权限闸（{@code PermissionAspect}）
 * 与操作日志切面看起来正常其实没生效（team-division.md R18）。
 *
 * <p>所有配置类都由 {@code @ComponentScan} 发现，不在这里逐个 {@code @Import}，
 * 这样各配置类的归属人可以独立追加，不会互相冲突。
 */
@Configuration
@ComponentScan(basePackages = "com.cmsteamwork.cms")
@PropertySource(value = "classpath:application.properties", encoding = "UTF-8")
public class AppConfig {

    /**
     * 解析 {@code application.properties} 里的 {@code ${CMS_DB_PASSWORD:}} 这类占位符。
     *
     * <p>必须显式声明（Spring 在没有 Boot 时不会自动注册）：占位符的解析顺序是
     * JVM 系统属性 → <b>系统环境变量</b> → {@code application.properties}，
     * 所以数据库口令只需设置环境变量即可覆盖，配置文件里不出现任何口令。
     */
    @Bean
    public static PropertySourcesPlaceholderConfigurer propertySourcesPlaceholderConfigurer() {
        PropertySourcesPlaceholderConfigurer configurer = new PropertySourcesPlaceholderConfigurer();
        configurer.setLocalOverride(false);
        configurer.setIgnoreUnresolvablePlaceholders(false);
        return configurer;
    }
}
