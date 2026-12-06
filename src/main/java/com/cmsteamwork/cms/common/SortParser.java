package com.cmsteamwork.cms.common;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 多字段排序参数解析（<b>归属 H</b> 的公共工具，SRS BR-SEARCH-007、api-spec §4.1）。
 *
 * <p>只接受 {@code 字段,asc|desc} 形式，可重复传多次，按出现顺序生效；
 * 字段必须在该列表的白名单里，否则 {@code 400 SORT_FIELD_INVALID}。
 * <b>客户端字符串永远不会进入 SQL</b>：这里输出的是白名单映射表里的列名常量。
 *
 * <p>末尾固定追加 {@code id ASC} 保证分页稳定（同一时间戳的行顺序不再依赖数据库实现）。
 * 这是 {@code #44} 的实现；后续其它列表也可以直接复用同一口径，避免每个列表各写一套。
 */
// H：列表排序的白名单解析。客户端只传字段，真正进 SQL 的是这里映射出来的列名。
public final class SortParser {

    /** 解析后的一项排序。{@code column} 是白名单里的常量，不是用户输入。 */
    public record Sort(String field, String column, boolean ascending) {
    }

    private SortParser() {
    }

    /**
     * @param rawSorts     原始 {@code sort} 参数，可重复
     * @param whitelist    字段名 → 列名；字段名用小写
     * @param defaultField 未传排序时使用的字段（方向固定 {@code desc}）
     * @param idColumn     分页稳定键的列名；末尾固定追加 {@code id ASC}（不需要时传 {@code null}）
     * @return 有序排序项
     * @throws ApiException {@code 400 SORT_FIELD_INVALID}
     */
    public static List<Sort> parse(List<String> rawSorts, Map<String, String> whitelist,
                                   String defaultField, String idColumn) {
        if (!whitelist.containsKey(defaultField)) {
            throw new IllegalArgumentException("默认排序字段不在白名单里：" + defaultField);
        }

        List<Sort> sorts = new ArrayList<>();
        Set<String> seenFields = new LinkedHashSet<>();
        // 只认“字段,方向”；不在白名单就 400 SORT_FIELD_INVALID。
        if (rawSorts != null) {
            for (String raw : rawSorts) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String[] parts = raw.split(",", -1);
                if (parts.length != 2) {
                    throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
                }
                String field = parts[0].trim().toLowerCase(Locale.ROOT);
                String direction = parts[1].trim().toLowerCase(Locale.ROOT);
                String column = whitelist.get(field);
                if (column == null || (!"asc".equals(direction) && !"desc".equals(direction))) {
                    throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
                }
                if (!seenFields.add(field)) {
                    // 同一字段重复出现没有意义，保留第一次的方向即可
                    continue;
                }
                sorts.add(new Sort(field, column, "asc".equals(direction)));
            }
        }
        if (sorts.isEmpty()) {
            sorts.add(new Sort(defaultField, whitelist.get(defaultField), false));
        }
        // 末尾补 id，保证同一时间的数据分页顺序稳定。
        if (idColumn != null) {
            sorts.add(new Sort("id", idColumn, true));
        }
        return sorts;
    }

    /** 拼成 {@code ORDER BY} 后面的片段；只由白名单常量组成。 */
    public static String toSql(List<Sort> sorts) {
        StringBuilder sql = new StringBuilder();
        for (Sort sort : sorts) {
            if (sql.length() > 0) {
                sql.append(", ");
            }
            sql.append(sort.column()).append(sort.ascending() ? " ASC" : " DESC");
        }
        return sql.toString();
    }
}
