/**
 * 操作留痕（<b>归属 H</b>）。
 *
 * <p>本包暂为空，由 H 落地：{@code AuditWriter}（只有 append，没有 update / delete）、
 * #19 留痕查询、{@code LatestTrailQuery}（最近驳回 / 下架）。
 *
 * <p>数据库层面已经先一步保证“留痕只增”：应用账号对 {@code audit_log} 只有
 * {@code SELECT} / {@code INSERT}（B 的 {@code R__app_grants.sql}、INV-04）。
 */
package com.cmsteamwork.cms.audit;
