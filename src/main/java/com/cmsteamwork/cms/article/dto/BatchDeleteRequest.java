package com.cmsteamwork.cms.article.dto;

import java.util.List;

/**
 * 批量删除草稿请求（#42，api-spec §6.5.1、openapi {@code BatchDeleteRequest}）。
 *
 * <p>数量校验在<b>去重之后</b>由 Service 完成：为空或去重后超过 50 条返回
 * {@code 400 BATCH_SIZE_INVALID}（40017）。因此这里刻意<b>不加</b> {@code @Size} /
 * {@code @NotEmpty}——加了只会先得到通用的 40000，和契约对不上。
 */
public record BatchDeleteRequest(List<Long> articleIds, Boolean confirm) {
}
