package com.cmsteamwork.cms.article.review.dto;

import java.util.List;

/**
 * 分页响应（<b>归属 H</b> 的公共分页对象口径，api-spec §1.5）。
 *
 * <p>H 的 common PR 尚未合入分页对象，审核队列先按契约字段落一个最小版本：
 * {@code {items, page, page_size, total}}。H 合并后若提供同名对象，审核队列改用它即可，
 * JSON 形状不变。
 */
public record PageResult<T>(List<T> items, int page, int pageSize, long total) {
}
