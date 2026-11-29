package com.cmsteamwork.cms.config;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查（B 负责，api-spec 登记的匿名接口，不计入 44 个业务接口）。
 *
 * <p>两件事要分清：
 * <ul>
 *   <li><b>HTTP 状态码</b>是给探针／负载均衡看的：数据库可用 → {@code 200}；
 *       不可用 → {@code 503}。绝不能“数据库挂了也回 200 UP”，那会让探针以为实例健康、
 *       把流量继续打到一个连不上库的节点上。</li>
 *   <li><b>响应体</b>的 {@code status} / {@code database} 同步反映 DOWN，
 *       方便运维直接看出是哪一层不可用。</li>
 * </ul>
 *
 * <p>不回显异常类名、SQL、堆栈：健康检查是匿名接口，这些信息会变成攻击者的免费情报
 * （例如据此判断用的是哪种连接池、超时策略）。异常细节只写进服务端日志。
 *
 * <p>失败时 {@code code} 复用 {@link ErrorCode#INTERNAL_ERROR}（50000），
 * 而不是为 503 新造一个错误码——错误码表归 H 维护，新增码要先改 api-spec。
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private static final String UP = "UP";
    private static final String DOWN = "DOWN";

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> health() {
        boolean databaseUp = isDatabaseUp();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", databaseUp ? UP : DOWN);
        data.put("database", databaseUp ? UP : DOWN);
        // api-spec §1.3：时间精确到秒，统一 +08:00
        data.put("checked_at", OffsetDateTime.now(ZoneOffset.ofHours(8))
                .withNano(0)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")));

        if (databaseUp) {
            return ResponseEntity.ok(ApiResponse.ok(data));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.of(ErrorCode.INTERNAL_ERROR, data));
    }

    /**
     * 拿一条连接并执行 {@code SELECT 1}。
     *
     * <p>用真实连接而不是缓存标志位：连不上就是连不上，不能靠“上次是好的”蒙混。
     * 代价是数据库不可用时要等连接池超时（{@code cms.db.pool.connection-timeout-ms}，默认 10 s）才有响应，
     * 所以这个接口只适合做低频探针，不适合放进压测或前端轮询。
     */
    private boolean isDatabaseUp() {
        try (Connection connection = dataSource.getConnection()) {
            Integer one = new JdbcTemplate(dataSource).queryForObject("SELECT 1", Integer.class);
            return connection.isValid(2) && Integer.valueOf(1).equals(one);
        } catch (Exception ex) {
            log.warn("健康检查：数据库不可用（{}）", ex.getClass().getSimpleName());
            return false;
        }
    }
}
