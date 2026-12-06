package com.cmsteamwork.cms.common;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * 查询参数里的时间解析（<b>归属 H</b> 的公共工具，api-spec §1.3、SRS §5.5）。
 *
 * <p>规则只有一条：<b>输入必须带时区偏移</b>（{@code Z} 或 {@code ±HH:MM}），
 * 不带偏移返回 {@code 400 PARAM_INVALID}；偏移不同但表示同一时刻的输入，
 * 统一换算成 UTC 的 {@link LocalDateTime} 再参与 SQL 比较。
 *
 * <p>库里的 DATETIME(3) 存 UTC，出口由 {@code JacksonConfig} 换算成 {@code +08:00}，
 * 因此这里与 {@code ArticleFilter} 的解析口径保持一致。
 */
// H：查询参数里的时间统一从这里转，必须带时区，最后换成 UTC 再比较。
public final class TimeParam {

    private TimeParam() {
    }

    /**
     * @param raw 原始查询参数；{@code null} / 空白表示未传
     * @return UTC 的 {@link LocalDateTime}；未传时为 {@code null}
     * @throws ApiException {@code 400 PARAM_INVALID}，时间格式不合法或没有时区偏移
     */
    public static LocalDateTime parseOrNull(String raw) {
        // 没传返回 null；格式不对直接 400，不替用户猜时区。
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(raw.trim())
                    .withOffsetSameInstant(ZoneOffset.UTC)
                    .toLocalDateTime();
        } catch (DateTimeParseException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
    }
}
