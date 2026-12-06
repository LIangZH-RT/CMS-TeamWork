package com.cmsteamwork.cms.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Flyway 装配（B 负责，architecture.md §2.10 Flyway 条、schema.md §8）。
 *
 * <p>本项目不用 Spring Boot，因此 Flyway 由这里手工声明，
 * 并用 {@code initMethod = "migrate"} 在容器启动时执行迁移，
 * 而不是靠 CLI 或 mvn 插件。<b>数据库结构只有这一条产生路径</b>，禁止手工改表（AGENTS.md §9）。
 *
 * <p>迁移使用与应用<b>相同</b>的数据源与账号：本机开发库没有“迁移账号 / 应用账号”的区分
 * （见 {@link DataSourceConfig} 的类注释）。因此这里也不再有占位符参数
 * ——原来那套是为了给 {@code R__app_grants.sql} 传账号名用的。
 */
@Configuration
public class FlywayConfig {

    @Value("${cms.db.schema}")
    private String schema;

    @Bean(initMethod = "migrate")
    public Flyway flyway(DataSource dataSource) {
        return Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration")
                .validateMigrationNaming(true)
                // V1~V11 已手工执行（2026-12-04），baseline 到 11 让 Flyway 跳过它们；
                // 后续新增迁移从 V12 开始正常跑。新环境首次启动时，baseline 也能让 Flyway
                // 在表已存在的情况下正常创建 schema_history（而不是报校验失败）。
                .baselineOnMigrate(true)
                .baselineVersion("11")
                .load();
    }
}
