package com.cmsteamwork.cms.common.dto;

import java.util.List;

/**
 * 批量结果（<b>归属 H</b> 的公共模型口径，api-spec §4.18；#40～#42 共用）。
 *
 * <p>整体请求始终 {@code 200}：批内某条失败只体现在该条的 {@code success / code} 上，
 * 不改变外层状态码（BR-BATCH-004）。{@code results} 按请求中去重后的顺序返回。
 *
 * <p>放在 {@code common/} 是 team-division.md §3.5 第 4 条的要求：#40、#41、#42 三处共用，
 * 留在某个业务包里必然出现第二份定义。
 */
public record BatchResult(int total, int succeeded, int failed, List<BatchItemResult> results) {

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
