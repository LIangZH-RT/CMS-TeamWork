/**
 * 博客前台公开接口（<b>归属 A</b>）。
 *
 * <p>本包实现：#30 公开列表、#31 公开详情（只读、强制只返回「已发布」）。
 * #32 按状态计数虽然也归 A，但它读的是后台文章模型，放在 {@code article/} 与 C 的
 * {@code ArticleFilter} 共用条件构造，不在此包。
 *
 * <p>边界（arch §3.1）：
 * <ul>
 *   <li>{@code publicapi} 不被任何后台包依赖，本包也不 import 任何后台业务包；</li>
 *   <li>只有 {@code SELECT}（{@code PublicArticleMapper} 里没有任何写语句）；</li>
 *   <li>{@code /api/public/**} 已在 B 的 {@code AuthzWhitelist} 登记为匿名入口；</li>
 *   <li>本包<b>不写</b> {@code status = 'PUBLISHED'}：可见性由 F 的
 *       {@code ArticleScopeBinder}（PUBLIC scope）与 {@code ArticleOwnershipInterceptor}
 *       在数据层追加（BR-ISO-004、INV-10、arch §5.5）。</li>
 * </ul>
 */
package com.cmsteamwork.cms.publicapi;
