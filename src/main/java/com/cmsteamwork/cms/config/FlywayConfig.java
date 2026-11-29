package com.cmsteamwork.cms.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

/**
 * Flyway 装配（B 负责，architecture.md §2.10 Flyway 条、schema.md §8）。
 *
 * <p>本项目不用 Spring Boot，因此 Flyway 由这里手工声明，
 * 并用 {@code initMethod = "migrate"} 在容器启动时执行迁移，
 * 而不是靠 CLI 或 mvn 插件。<b>数据库结构只有这一条产生路径</b>，禁止手工改表（AGENTS.md §9）。
 *
 * <p>两个关键点：
 * <ol>
 *   <li>迁移用<b>迁移账号</b>（DDL + GRANT），应用账号只拿 DML，见 {@link DataSourceConfig}；</li>
 *   <li>{@code R__app_grants.sql} 里的账号名、主机、schema 名用<b>占位符</b>传入，
 *       换机器只改环境变量，不动脚本。</li>
 * </ol>
 */
@Configuration
public class FlywayConfig {

    @Value("${cms.db.schema}")
    private String schema;

    @Value("${cms.db.app.username}")
    private String appUser;

    @Value("${cms.db.grant-host}")
    private String appHost;

    @Bean(initMethod = "migrate")
    public Flyway flyway(@Qualifier("migrationDataSource") DataSource migrationDataSource) {
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("appSchema", schema);
        placeholders.put("appUser", appUser);
        placeholders.put("appHost", appHost);

        return Flyway.configure()
                .dataSource(migrationDataSource)
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration")
                .placeholders(placeholders)
                .validateMigrationNaming(true)
                .baselineOnMigrate(false)
                .load();
    }
}
