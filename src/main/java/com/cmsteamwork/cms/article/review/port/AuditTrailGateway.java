package com.cmsteamwork.cms.article.review.port;

/**
 * 审核流对留痕的端口（<b>由 D 声明，归属 H 实现</b>）。
 *
 * <p>按 team-division.md §3.5 第 11 条的「端口 + 适配」：{@code audit_log} 归 H，
 * D 只声明审核流需要的两项能力，由 H 的 {@code AuditWriter} / 留痕查询来实现。
 *
 * <p>实现约定（供 H 适配时对照）：
 * <ul>
 *   <li>{@link #append} 必须在调用方事务内执行，与状态迁移共同成功（FR-AUDIT-001、SRS §5.6）；</li>
 *   <li>{@link #append} 写入前必须按 AUD-01～AUD-08 校验条件字段（schema §6.2），
 *       尤其 AUD-06：{@code related_submission_id} 必须指向<b>同一篇文章</b>的<b>本轮</b> SUBMIT；
 *       违反属调用方代码错误，抛 {@code AuditRuleViolationException} → 500 50000；</li>
 *   <li>{@link #currentSubmissionId} 返回该文章最近一条 SUBMIT 留痕的 ID，从未提交过返回 {@code null}。</li>
 * </ul>
 */
public interface AuditTrailGateway {

    /** 追加一条审核结论留痕；调用方必须已经在事务中。 */
    void append(ReviewAuditEvent event);

    /**
     * 当前提交轮次 = 该文章最近一条「提交审核」留痕的 ID（api-spec §4.10 {@code current_submission_id}）。
     *
     * @return 从未提交过时为 {@code null}
     */
    Long currentSubmissionId(long articleId);
}
