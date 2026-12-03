/**
 * 操作留痕（<b>归属 H</b>）。
 *
 * <p>本包由 H 落地：{@code AuditWriter}（只有 append，没有 update / delete）、
 * #19 留痕查询、{@code LatestTrailQuery}（最近驳回 / 下架）。
 *
 * <p>“留痕只增不改不删”（INV-04）由本包自己保证：{@code AuditWriter} 只有 append，
 * 不提供 update / delete 方法。2026-11-29 起开发库不再用双账号权限兜底这一步，
 * 约束从“数据库拒绝”降为“包内没有写错的机会”——评审时请盯住本包不要长出删除方法。
 *
 * <p><b>TEAM-ACK（2026-12-04）</b>：{@code AuditRecord} / {@code AuditTrailQuery} /
 * {@code AuditWriter} / {@code entity/AuditLogEntity} / {@code mapper/AuditLogMapper}
 * 原为 D 在 #21 里为审核流落下的实现，已按 team-division §3.5 第 11 条撤下并移交
 * （{@code .review-handoff/stand-ins-for-G-and-H.patch}）。为了让 #21 合并后 Spring
 * 上下文可装配（{@code ReviewActionService} 依赖 {@code AuditTrailGateway}），
 * 这些文件在本 PR 里原样恢复，并新增 {@code AuditTrailAdapter} 实现该端口。
 * 这属于 module-boundaries §4 的“书面 Approve”例外——<b>请 H 在 PR #21 上 ack 认领</b>；
 * 未 ack 前它们的归属仍是 H，改动应走 H 的评审。
 */
package com.cmsteamwork.cms.audit;
