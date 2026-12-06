/**
 * 操作留痕（<b>归属 H</b>）。
 *
 * <p>本包交付四件事：
 * <ul>
 *   <li>{@code AuditWriter}：7 类留痕的唯一写入口，只有 append，没有 update / delete（INV-04、BR-AUDIT-001）；</li>
 *   <li>{@code AuditLogQueryService} + {@code AuditLogController}：接口 #19 的文章留痕查询；</li>
 *   <li>{@code LatestTrailQuery}：列表「最近一次驳回 / 下架」的窗口查询（architecture.md §5.6）；</li>
 *   <li>{@code AuditOperatorIdResolver}：把 {@code auth/} 的当前用户适配给 {@code common/aop/}，
 *       使操作日志切面不必依赖业务包。</li>
 * </ul>
 *
 * <p>「留痕只增不改不删」（INV-04）由本包自己保证：写入口只有 {@code AuditWriter#append}，
 * 查询只有两份只读 Mapper。2026-11-29 起开发库不再用双账号权限兜底这一步，
 * 约束从「数据库拒绝」降为「包内没有写错的机会」——评审时请盯住本包不要长出删除方法。
 *
 * <p><b>TEAM-ACK（2026-12-05）</b>：{@code AuditRecord} / {@code AuditTrailQuery} /
 * {@code AuditWriter} / {@code entity/AuditLogEntity} / {@code mapper/AuditLogMapper}
 * 最初是 D 在 #21 里为审核流落下的最小实现（按 team-division §3.5 第 11 条移交）。
 * H 已在本 PR 里认领并扩展为 7 类事件，同时保留 D 的审核流端口
 * {@code AuditTrailAdapter} 不动，避免影响已合入的审核动作。
 */
package com.cmsteamwork.cms.audit;
