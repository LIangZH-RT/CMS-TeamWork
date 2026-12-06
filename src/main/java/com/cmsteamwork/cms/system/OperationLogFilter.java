package com.cmsteamwork.cms.system;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.SortParser;
import com.cmsteamwork.cms.common.TimeParam;
import com.cmsteamwork.cms.common.enums.OplogModule;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * #44 操作日志查询条件（<b>归属 H</b>，api-spec §8.2）。
 *
 * <p>参数解析与白名单校验集中在这里，Controller 不重复解析：
 * <ul>
 *   <li>{@code page} / {@code page_size}：默认 1 / 20，页码≥1、每页 1～100；</li>
 *   <li>{@code module}：必须是 {@code OplogModule} 的六个取值之一；</li>
 *   <li>{@code from} / {@code to}：必须带时区偏移，左闭右开；</li>
 *   <li>{@code sort}：只允许 {@code created_at,asc|desc}，默认 {@code created_at,desc}。</li>
 * </ul>
 *
 * <p>{@code orderBy} 只由白名单常量拼成，客户端字符串不会进入 SQL（BR-SEARCH-007）。
 */
// H：#44 的查询条件，分页、操作人、模块、成功、时间、排序都在这解析。
public final class OperationLogFilter {

    /** 排序白名单：接口字段名 → SQL 列；末尾固定追加 id（BR-SEARCH-007 只允许 created_at）。 */
    private static final Map<String, String> SORT_COLUMNS = new LinkedHashMap<>();

    static {
        SORT_COLUMNS.put("created_at", "l.created_at");
    }

    private final Long operatorId;
    private final OplogModule module;
    private final Boolean success;
    private final LocalDateTime from;
    private final LocalDateTime to;
    private final String orderBy;
    private final int page;
    private final int pageSize;

    private OperationLogFilter(Long operatorId, OplogModule module, Boolean success,
                               LocalDateTime from, LocalDateTime to, String orderBy,
                               int page, int pageSize) {
        this.operatorId = operatorId;
        this.module = module;
        this.success = success;
        this.from = from;
        this.to = to;
        this.orderBy = orderBy;
        this.page = page;
        this.pageSize = pageSize;
    }

    public static OperationLogFilter of(Long operatorId, String moduleCode, Boolean success,
                                        String from, String to, List<String> sorts,
                                        Integer page, Integer pageSize) {
        // 时间必须带偏移，排序只允许 created_at；不合法统一 400。
        int resolvedPage = page == null ? 1 : page;
        int resolvedPageSize = pageSize == null ? 20 : pageSize;
        if (resolvedPage < 1 || resolvedPageSize < 1 || resolvedPageSize > 100) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }

        OplogModule module = null;
        if (moduleCode != null && !moduleCode.isBlank()) {
            try {
                module = OplogModule.from(moduleCode);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
        }

        List<SortParser.Sort> parsedSorts = SortParser.parse(sorts, SORT_COLUMNS, "created_at", "l.id");

        return new OperationLogFilter(
                operatorId,
                module,
                success,
                TimeParam.parseOrNull(from),
                TimeParam.parseOrNull(to),
                SortParser.toSql(parsedSorts),
                resolvedPage,
                resolvedPageSize);
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public OplogModule getModule() {
        return module;
    }

    /** XML 里用字符串比较，避免在 OGNL 里调用枚举方法。 */
    public String getModuleCode() {
        return module == null ? null : module.code();
    }

    public Boolean getSuccess() {
        return success;
    }

    public LocalDateTime getFrom() {
        return from;
    }

    public LocalDateTime getTo() {
        return to;
    }

    public String getOrderBy() {
        return orderBy;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }
}
