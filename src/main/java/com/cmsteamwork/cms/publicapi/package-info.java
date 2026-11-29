/**
 * 博客前台公开接口（<b>归属 A</b>）。
 *
 * <p>本包暂为空，由 A 在 M4 落地：#30 公开列表、#31 公开详情（只读、强制只返回“已发布”）。
 *
 * <p>边界（arch §3.1）：{@code publicapi} 不被任何后台包依赖，且只有 SELECT；
 * {@code /api/public/**} 已在 B 的 {@code AuthzWhitelist} 登记为匿名入口，
 * 它不套用后台归属过滤，而是强制 {@code status = 'PUBLISHED'}（BR-ISO-004、INV-10）。
 */
package com.cmsteamwork.cms.publicapi;
