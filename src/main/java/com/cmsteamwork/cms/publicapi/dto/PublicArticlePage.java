package com.cmsteamwork.cms.publicapi.dto;

import java.util.List;

/**
 * 公开列表 #30 的响应体（api-spec §11.1）：分页元信息 + 列表项 + 可选的导航聚合。
 *
 * <p>不复用 {@code common/dto/PageResult}：那份形状是 {@code {items,page,page_size,total}}，
 * 公开列表多一个 {@code facets}，若在外面再包一层，JSON 就会多出一层嵌套，与 §11.1 的示例不一致。
 * 字段名在序列化时由 Jackson 的 snake_case 策略统一转换。
 */
public record PublicArticlePage(
        List<PublicArticleListItem> items,
        int page,
        int pageSize,
        long total,
        PublicFacets facets) {
}
