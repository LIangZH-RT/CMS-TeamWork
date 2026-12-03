package com.cmsteamwork.cms.article.dto;

import java.util.List;

/**
 * 批量操作逐条结果（api-spec §4.18、openapi {@code BatchResult}）。
 *
 * <p>批量接口整体返回 200：某一条失败不影响其他条（逐条独立事务，BR-BATCH-003），
 * 失败原因放在该条的 {@code code} / {@code message} 里；不存在与无权都是 {@code 40400}，
 * 不泄露资源是否存在（BR-BATCH-004）。
 */
public record BatchResultView(int total, int succeeded, int failed, List<BatchItemView> results) {

    /** 单条结果。{@code success=true} 时 {@code code=0}、{@code message="OK"}。 */
    public record BatchItemView(long id, boolean success, int code, String message) {
    }
}
