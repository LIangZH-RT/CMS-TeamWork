/**
 * 审核流端口（<b>归属 D</b>，team-division.md §3.5 第 11 条的「端口 + 适配」）。
 *
 * <p>审核流依赖的三样东西，所有者都尚未合入：
 * <ul>
 *   <li>{@link com.cmsteamwork.cms.article.review.port.ReviewArticleGateway} ——
 *       文章状态迁移，所有者 G（状态机）与 C（写路径收口）；</li>
 *   <li>{@link com.cmsteamwork.cms.article.review.port.AuditTrailGateway} ——
 *       业务留痕的写入与轮次查询，所有者 H；</li>
 *   <li>共享枚举 {@code ArticleStatus} / {@code AuditAction}，所有者 H（{@code common/enums}）。</li>
 * </ul>
 *
 * <p>因此形状按「审核流需要什么」定义在本包，由所有者实现或适配；不在
 * {@code article/flow}、{@code audit/}、{@code common/} 里落替身，也不复制对方的类
 * （module-boundaries.md 第 3 节第 4、5 条）。
 *
 * <p>当前这些接口没有实现类：审核写接口在所有者合入前无法装配 Bean，
 * 这是有意的阻塞，而不是遗漏（module-boundaries.md 第 4 节）。
 */
package com.cmsteamwork.cms.article.review.port;
