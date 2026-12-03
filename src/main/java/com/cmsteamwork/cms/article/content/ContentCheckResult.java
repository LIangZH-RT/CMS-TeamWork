package com.cmsteamwork.cms.article.content;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正文校验结果（api-spec §6.0）。
 *
 * @param inlineMediaIds 正文图片引用的媒体 ID（已按 {@code /api/media/{id}} 形态取出）
 * @param violations     违规位置与原因；{@code line} 从 1 开始
 */
public record ContentCheckResult(List<Long> inlineMediaIds, List<Violation> violations) {

    /** 单条违规。{@code reason} 直接进 {@code 400 CONTENT_REJECTED} 的 {@code data.field_errors}。 */
    public record Violation(int line, String reason) {
    }

    public boolean hasViolation() {
        return !violations.isEmpty();
    }

    /** 转成 api-spec §1.4 的字段明细结构：{@code data.field_errors = [{field, reason}]}。 */
    public Map<String, Object> fieldErrors() {
        List<Map<String, String>> errors = violations.stream()
                .map(v -> {
                    Map<String, String> item = new LinkedHashMap<>();
                    item.put("field", "content");
                    item.put("reason", "第 " + v.line() + " 行：" + v.reason());
                    return item;
                })
                .toList();
        return Map.of("field_errors", errors);
    }
}
