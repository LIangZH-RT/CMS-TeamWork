package com.cmsteamwork.cms.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;

/**
 * 数据源与事务（B 负责，architecture.md §2.10“配置类”条）。
 *
 * <p><b>单一数据源</b>：Flyway 与应用共用同一个连接池、同一个数据库账号。
 *
 * <p>这里在 2026-11-29 做过一次简化，原因记在此处以免日后被“优化”回去：
 * 本项目没有公共数据库，每个人在本机用自己的库开发，通常是 root。
 * 原来那套「迁移账号 cms_migrate + 应用账号 cms_app + R__app_grants.sql 精确授权」
 * 是为“应用账号拿不到 DELETE、改不了 RBAC”准备的，代价是要维护两套账号、一个授权脚本，
 * 而收益只有在“真的有一个共享库、且有人能用 root 绕过”时才成立。
 * 现在这层收益不存在，因此：
 * <ul>
 *   <li>删掉 {@code migrationDataSource} 与 {@code R__app_grants.sql}；</li>
 *   <li>原来由数据库权限兜底的三条约束（留痕只增不改、RBAC 运行时只读、
 *       逻辑删除表没有 DELETE）改由 <b>Service 层</b>保证；</li>
 *   <li>偏离已记入 {@code doc/context/architecture.md} 与 {@code doc/context/progress-tracker.md}（由 A 维护）。</li>
 * </ul>
 *
 * <p><b>口令来源</b>：系统环境变量 {@code CMS_DB_USER} / {@code CMS_DB_PASSWORD}，
 * 本类不读任何硬编码口令；口令为空时启动即失败并给出明确提示，
 * 避免用空口令连上一个意料之外的库。
 */
@Configuration
@EnableTransactionManagement
public class DataSourceConfig {

    /** MySQL 8 的 JDBC 驱动类名（Connector/J 8.x）。 */
    private static final String DB_DRIVER_CLASS = "com.mysql.cj.jdbc.Driver";

    @Value("${cms.db.url}")
    private String jdbcUrl;

    @Value("${cms.db.username}")
    private String username;

    @Value("${cms.db.password:}")
    private String password;

    @Value("${cms.db.pool.maximum-pool-size:10}")
    private int maximumPoolSize;

    @Value("${cms.db.pool.minimum-idle:2}")
    private int minimumIdle;

    @Value("${cms.db.pool.connection-timeout-ms:10000}")
    private long connectionTimeoutMs;

    /** 唯一的数据源：业务代码与 Flyway 都用它。 */
    @Bean(name = "dataSource", destroyMethod = "close")
    @Primary
    public HikariDataSource dataSource() {
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "数据库口令未配置：环境变量 CMS_DB_PASSWORD 为空。"
                            + "数据库登录信息只允许来自系统环境变量，不得写进 application.properties。"
                            + "建库脚本见 scripts/mysql/bootstrap-db.ps1，说明见 doc/be/b-auth-runbook.md。");
        }
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setPoolName("cms");
        dataSource.setJdbcUrl(jdbcUrl);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        // 显式声明驱动类：部署在 Tomcat 里时，驱动 jar 位于 WEB-INF/lib，
        // DriverManager 的 ServiceLoader 扫描看不到它（那是系统类加载器的范围），
        // 不写这一行 Flyway / Hikari 会报 “No suitable driver”。
        dataSource.setDriverClassName(DB_DRIVER_CLASS);
        dataSource.setMaximumPoolSize(maximumPoolSize);
        dataSource.setMinimumIdle(minimumIdle);
        dataSource.setConnectionTimeout(connectionTimeoutMs);
        dataSource.setAutoCommit(true);
        return dataSource;
    }

    @Bean
    @Primary
    public DataSourceTransactionManager transactionManager(DataSource dataSource) {
        DataSourceTransactionManager manager = new DataSourceTransactionManager();
        manager.setDataSource(dataSource);
        return manager;
    }
}
