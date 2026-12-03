package com.cmsteamwork.cms.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.cmsteamwork.cms.security.ArticleOwnershipInterceptor;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;
import java.io.IOException;

/**
 * MyBatis-Plus 手工装配（B 负责，architecture.md §2.10）。
 *
 * <p>没有 Spring Boot 的 starter，{@link SqlSessionFactory} 必须自己声明：
 * 数据源取 {@link DataSourceConfig} 里那个唯一的数据源、插件链与 {@link GlobalConfig} 由本类提供、
 * {@code @MapperScan} 只注册带 {@link Mapper} 注解的接口（避免把普通接口误注册成 Mapper）。
 *
 * <p>{@code @DependsOn("flyway")}：先迁移、后建会话工厂（arch §2.10 Flyway 条），
 * 否则第一次启动时 MyBatis 可能在表还没建好时初始化失败。
 */
@Configuration
@MapperScan(basePackages = "com.cmsteamwork.cms", annotationClass = Mapper.class)
public class MybatisPlusConfig {

    @Bean
    @DependsOn("flyway")
    public MybatisSqlSessionFactoryBean sqlSessionFactory(@Qualifier("dataSource") DataSource dataSource,
                                                         MybatisPlusInterceptor mybatisPlusInterceptor,
                                                         GlobalConfig globalConfig) throws IOException {
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setPlugins(mybatisPlusInterceptor);
        factoryBean.setGlobalConfig(globalConfig);

        // 手写 XML 放在 classpath:mapper/**/*.xml；目录为空时也允许启动
        Resource[] mapperXml = new PathMatchingResourcePatternResolver().getResources("classpath*:mapper/**/*.xml");
        if (mapperXml.length > 0) {
            factoryBean.setMapperLocations(mapperXml);
        }
        return factoryBean;
    }

    /**
     * 插件链。顺序有意义。
     *
     * <p><b>归属拦截器必须排在分页插件之前</b>：分页插件在 {@code beforeQuery} 里根据当前 SQL
     * 生成并执行 count 语句，只有先追加归属条件，`total` 才是「过滤后的结果集」
     * （X-ISO-03、BR-SEARCH-003）。这与 MyBatis-Plus 官方对多租户插件的顺序建议一致
     * （多租户 → 分页 → 乐观锁 → 防全表更新）。
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 归属隔离：给所有针对 article 的 SELECT 追加 author_id / status 条件（INV-02，arch §5.3）
        interceptor.addInnerInterceptor(new ArticleOwnershipInterceptor());
        // 分页：列表、筛选、计数的 total 必须基于过滤后的结果集（X-ISO-03、BR-SEARCH-003）
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        // 乐观锁：article.version + 请求带 expected_version，不一致返回 409 40907
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        // 防全表更新 / 删除：漏写 where 的 UPDATE/DELETE 直接抛异常，而不是改掉整张表
        interceptor.addInnerInterceptor(new BlockAttackInnerInterceptor());
        return interceptor;
    }

    /** 把 {@link MetaObjectFillHandler} 接到 MP 的全局配置上（不接则自动填充静默不生效）。 */
    @Bean
    public GlobalConfig globalConfig(MetaObjectHandler metaObjectHandler) {
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setMetaObjectHandler(metaObjectHandler);
        globalConfig.setBanner(false);
        return globalConfig;
    }
}
