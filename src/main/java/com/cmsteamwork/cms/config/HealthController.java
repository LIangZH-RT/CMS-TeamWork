package com.cmsteamwork.cms.config;

import com.cmsteamwork.cms.common.ApiResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * M0 冒烟接口（B 负责，team-division.md §2.4）。
 *
 * <p><b>这是临时接口，不属于 44 个接口，也不计入交付。</b>
 * 它只用来在骨架阶段证明四件事都成立：WAR 起来了、数据源连上了、Flyway 迁移跑过了、容器能出 JSON。
 * 进入 M1 前由 B 删除，或由 A 在 api-spec 登记后加入认证与权限覆盖检查的白名单。
 * 当前已在 {@link com.cmsteamwork.cms.security.AuthzWhitelist} 中登记为匿名白名单。
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }
    @GetMapping
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        // api-spec §1.3：时间精确到秒，统一 +08:00
        data.put("checked_at", OffsetDateTime.now(ZoneOffset.ofHours(8))
                .withNano(0)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")));
        try {
            Integer one = new JdbcTemplate(dataSource).queryForObject("SELECT 1", Integer.class);
            data.put("database", Integer.valueOf(1).equals(one) ? "UP" : "DOWN");
        } catch (RuntimeException ex) {
            data.put("database", "DOWN");
            data.put("database_error", ex.getClass().getSimpleName());
        }
        return ApiResponse.ok(data);
    }
}
