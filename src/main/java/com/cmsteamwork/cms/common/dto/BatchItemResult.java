package com.cmsteamwork.cms.common.dto;

/**
 * 批量结果的单条（api-spec §4.18）。
 *
 * <p><b>归属 H 的公共模型</b>：#40～#42 的批量接口共用。
 * {@code code} 与对应单条接口的错误码一致：不存在与无权都是 {@code 40400}，
 * {@code message} 也相同，逐条结果不泄露存在性（BR-BATCH-004、INV-09）。
 */
public record BatchItemResult(long id, boolean success, int code, String message) {

    public static BatchItemResult ok(long id) {
        return new BatchItemResult(id, true, 0, "OK");
    }

    public static BatchItemResult failed(long id, int code, String message) {
        return new BatchItemResult(id, false, code, message);
    }
}
