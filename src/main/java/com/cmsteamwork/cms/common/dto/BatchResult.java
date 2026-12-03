package com.cmsteamwork.cms.common.dto;

import java.util.List;

/**
 * 批量操作逐条结果（api-spec §4.18、openapi {@code BatchResult}）。
 *
 * <p><b>归属 H 的公共模型</b>：#40～#42 共用一份，避免三处各写一个同形对象。
 * 本类由 C 在 #22 评审后从 {@code article/dto} 挪到 {@code common/dto}，JSON 形状不变。
 *
 * <p>批量接口整体恒为 200：某一条失败不影响其他条（逐条独立事务，BR-BATCH-003），
 * 失败原因放在该条的 {@code code} / {@code message} 里；不存在与无权都是 {@code 40400}，
 * 不泄露资源是否存在（BR-BATCH-004）。{@code results} 按请求中去重后的顺序返回。
 */
public record BatchResult(int total, int succeeded, int failed, List<BatchItemResult> results) {

    /** 由逐条结果汇总 total / succeeded / failed，调用方只负责按顺序收集 results。 */
    public static BatchResult of(List<BatchItemResult> results) {
        int succeeded = 0;
        for (BatchItemResult result : results) {
            if (result.success()) {
                succeeded++;
            }
        }
        return new BatchResult(results.size(), succeeded, results.size() - succeeded, results);
    }
}
