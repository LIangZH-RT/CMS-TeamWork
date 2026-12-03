package com.cmsteamwork.cms.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 统一 JSON 配置（<b>归属 H</b>，见 team-division.md §2.1 H “M0 交付 / v2.6 修订”条与决策 T8）。
 *
 * <p>B 在 M0 骨架里先放一个可用的最小实现，H 的 common PR 合并后以 H 的版本为准。
 * 这里只落 api-spec 已经写死的三条约定，不引入任何业务判断：
 * <ol>
 *   <li>字段命名 <b>snake_case</b>（api-spec §1.2）；</li>
 *   <li>时间 <b>ISO 8601 且带时区偏移</b>：入库/存储用 UTC 的 {@link LocalDateTime}，
 *       出口一律换算成 {@code +08:00}；入口必须带偏移，否则 400（api-spec §1.3、SRS §5.5）；</li>
 *   <li>未知字段 <b>不忽略</b>：写接口收到未定义字段必须 400 FIELD_NOT_WRITABLE（api-spec §1.2、TU-13）。</li>
 * </ol>
 */
@Configuration
public class JacksonConfig {

    /** 接口统一输出时区（SRS §5.5：后台界面按 Asia/Shanghai 显示并标明时区）。 */
    public static final ZoneId API_ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter API_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    @Bean
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(javaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        // 未知字段 → UnrecognizedPropertyException → 全局异常处理映射为 400 40001
        mapper.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        // 时间是 LocalDateTime，不做上下文时区调整，避免偏移被悄悄改掉
        mapper.disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE);
        // 整数不得从小数截断：{"submission_id": 9031.9} 必须 400 40010，不能静默变成 9031。
        // 关闭后抛 InvalidFormatException（JsonMappingException 子类），由全局异常处理按字段名判定。
        mapper.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        // 空值语义：SRS §6.6 / api-spec §1.2 要求“不存在”的字段返回 null，不得省略
        mapper.setSerializationInclusion(JsonInclude.Include.ALWAYS);
        return mapper;
    }

    private JavaTimeModule javaTimeModule() {
        JavaTimeModule module = new JavaTimeModule();
        module.addSerializer(LocalDateTime.class, new UtcToShanghaiSerializer());
        module.addDeserializer(LocalDateTime.class, new OffsetRequiredDeserializer());
        return module;
    }

    /** 库里是 UTC 的 {@link LocalDateTime} → 输出 {@code 2026-10-04T09:00:00+08:00}。 */
    static final class UtcToShanghaiSerializer extends JsonSerializer<LocalDateTime> {
        @Override
        public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers)
                throws IOException {
            java.time.OffsetDateTime shanghai = value.atOffset(ZoneOffset.UTC)
                    .withOffsetSameInstant(API_ZONE.getRules().getOffset(value));
            gen.writeString(API_FORMATTER.format(shanghai.withNano(0)));
        }
    }

    /**
     * 入口必须带时区偏移（{@code Z} 或 {@code ±HH:MM}）。
     * 偏移不同但表示同一时刻的输入，按同一时刻存储（FR-SUBMIT-003 验收⑤）。
     */
    static final class OffsetRequiredDeserializer extends JsonDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            String text = parser.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            try {
                return OffsetDateTime.parse(text.trim())
                        .withOffsetSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();
            } catch (DateTimeParseException ex) {
                throw InvalidFormatException.from(parser,
                        "时间必须带时区偏移，例如 2026-10-04T09:00:00+08:00", text, OffsetDateTime.class);
            }
        }
    }
}
