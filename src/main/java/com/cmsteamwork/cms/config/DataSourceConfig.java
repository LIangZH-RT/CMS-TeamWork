package com.cmsteamwork.cms.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;

/**
 * 数据源与事务（B 负责，architecture.md §2.10“配置类”条、schema.md §8 执行方式）。
 *
 * <p><b>两个账号，物理隔离</b>：
 * <ul>
 *   <li>{@code migrationDataSource} —— 迁移账号，持有 DDL 与 GRANT 权限，<b>只被 Flyway 使用</b>，
 *       应用运行期不会拿它执行任何 SQL；</li>
 *   <li>{@code dataSource}（{@code @Primary}）—— 应用账号，只有
 *       {@code R__app_grants.sql} 授予的 DML 权限，所以“留痕不可删、账号不可删”是数据库层面的事实
 *       （INV-04、BR-AUDIT-001、BR-USER-002）。</li>
 * </ul>
 *
 * <p><b>口令来源</b>：全部来自系统环境变量（{@code CMS_DB_APP_PASSWORD} / {@code CMS_DB_MIGRATE_PASSWORD}），
 * 本类不读任何硬编码口令；未设置时启动即失败并给出明确提示，避免用空口令连上一个意外的库。
 */
@Configuration
@EnableTransactionManagement
public class DataSourceConfig {

    /** MySQL 8 的 JDBC 驱动类名（Connector/J 8.x）。 */
    private static final String DB_DRIVER_CLASS = "com.mysql.cj.jdbc.Driver";

    @Value("${cms.db.url}")
    private String jdbcUrl;

    @Value("${cms.db.app.username}")
    private String appUsername;

    @Value("${cms.db.app.password:}")
    private String appPassword;

    @Value("${cms.db.migrate.username}")
    private String migrateUsername;

    @Value("${cms.db.migrate.password:}")
    private String migratePassword;

    @Value("${cms.db.pool.maximum-pool-size:10}")
    private int maximumPoolSize;

    @Value("${cms.db.pool.minimum-idle:2}")
    private int minimumIdle;

    @Value("${cms.db.pool.connection-timeout-ms:10000}")
    private long connectionTimeoutMs;

    /**
     * 迁移账号的数据源（Flyway 专用）。刻意<b>不加</b> {@code @Primary}：
     * 业务代码拿到的一定是应用账号，不可能误用迁移账号绕过权限约束。
     */
    @Bean(name = "migrationDataSource", destroyMethod = "close")
    public HikariDataSource migrationDataSource() {
        return build("cms-migration", "CMS_DB_MIGRATE_USER", "CMS_DB_MIGRATE_PASSWORD", migrateUsername, migratePassword);
    }

    /** 应用账号的数据源，也是业务代码唯一可见的数据源。 */
    @Bean(name = "dataSource", destroyMethod = "close")
    @Primary
    public HikariDataSource dataSource() {
        return build("cms-app", "CMS_DB_APP_USER", "CMS_DB_APP_PASSWORD", appUsername, appPassword);
    }

    @Bean
    @Primary
    public DataSourceTransactionManager transactionManager(@Qualifier("dataSource") DataSource dataSource) {
        DataSourceTransactionManager manager = new DataSourceTransactionManager();
        manager.setDataSource(dataSource);
        return manager;
    }

    private HikariDataSource build(String poolName, String userEnvName, String passwordEnvName,
                                   String username, String password) {
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "数据库口令未配置：环境变量 " + passwordEnvName + " 为空。"
                            + "请先设置该环境变量（数据库登录信息只允许来自系统环境变量，不得写进 application.properties）。"
                            + "初始化脚本见 scripts/mysql/bootstrap-db.sql，说明见 doc/be/b-auth-runbook.md。");
        }
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setPoolName(poolName);
        dataSource.setJdbcUrl(jdbcUrl);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        // 显式声明驱动类：部署在 Tomcat 里时，驱动 jar 位于 WEB-INF/lib，
        // DriverManager 的 ServiceLoader 扫描看不到它（那是系统类加载器的范围），
        // 不写这一行 Flyway / Hikari 会报 “No suitable driver”。
        // 指定类名后 Hikari 会 Class.forName，驱动的静态块把自身注册进 DriverManager。
        dataSource.setDriverClassName(DB_DRIVER_CLASS);
        dataSource.setMaximumPoolSize(maximumPoolSize);
        dataSource.setMinimumIdle(minimumIdle);
        dataSource.setConnectionTimeout(connectionTimeoutMs);
        dataSource.setAutoCommit(true);
        return dataSource;
    }
}
