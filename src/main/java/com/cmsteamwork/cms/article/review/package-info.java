/**
 * 审核流（<b>归属 D</b>，team-division.md §2.1 D、api-spec §7）。
 *
 * <p>本包负责：
 * <ul>
 *   <li>接口 #14 审核队列、#15 审核标准与驳回类别、#16 审核通过、#17 驳回、#18 下架、
 *       #40 批量审核通过、#41 批量下架；</li>
 *   <li>两张字典表的读服务：{@code ReviewStandardService}（{@code review_standard}）、
 *       {@code RejectCategoryService}（{@code reject_category}），均由 D 拥有（V8 迁移）；</li>
 *   <li>逐条独立事务的批量编排：{@code BatchReviewService}（arch §6.5）。</li>
 * </ul>
 *
 * <p>边界（必须遵守）：
 * <ul>
 *   <li>审核接口的 DTO 里<b>没有任何内容字段</b>，管理员不能借审核改内容（INV-03、BR-007）；</li>
 *   <li>文章状态只能经 {@code article/flow} 的状态机写（INV-01），本包没有
 *       {@code UPDATE article SET status}；</li>
 *   <li>留痕只能经 {@code audit/AuditWriter} 写，且与业务同事务（FR-AUDIT-001、INV-04）；</li>
 *   <li>权限只在 Controller 的 {@code @RequiresPermission} 判（404），本包不判角色；</li>
 *   <li>对他人的表只做只读联表（{@code ReviewQueueMapper} 的 XML 只有 SELECT），
 *       写操作一律走所有者提供的入口。</li>
 * </ul>
 *
 * <p>依赖说明：{@code article/flow} 的状态机与 {@code audit/AuditWriter} 的真正所有者分别是 G、H；
 * 本轮它们尚未合入，本包暂时依赖 D 落下的<b>最小实现</b>，合入后以所有者版本为准。
 */
package com.cmsteamwork.cms.article.review;
