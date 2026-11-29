/**
 * 操作留痕（<b>归属 H</b>）。
 *
 * <p>本包暂为空，由 H 落地：{@code AuditWriter}（只有 append，没有 update / delete）、
 * #19 留痕查询、{@code LatestTrailQuery}（最近驳回 / 下架）。
 *
 * <p>“留痕只增不改不删”（INV-04）由本包自己保证：{@code AuditWriter} 只有 append，
 * 不提供 update / delete 方法。2026-11-29 起开发库不再用双账号权限兜底这一步，
 * 约束从“数据库拒绝”降为“包内没有写错的机会”——评审时请盯住本包不要长出删除方法。
 */
package com.cmsteamwork.cms.audit;
