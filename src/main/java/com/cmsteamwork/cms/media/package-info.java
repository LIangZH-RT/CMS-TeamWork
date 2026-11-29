/**
 * 媒体资源（<b>归属 E</b>）。
 *
 * <p>本包暂为空，由 E 在 M2 落地：上传 #28、媒体出口 #29、下载 #43、
 * {@code StorageService}、{@code MediaAccessPolicy}、{@code MediaRefService}。
 *
 * <p>两条与 B 有关的边界：
 * <ul>
 *   <li>{@code /api/media/**} 已在 B 的 {@code AuthzWhitelist} 登记为<b>可选认证</b>：
 *       匿名可达，有会话时识别身份，任何情况都不返回 401（arch §5.4）；</li>
 *   <li>{@code cms.storage.root} 已在 {@code application.properties} 定义，
 *       且不得出现在任何静态资源映射里（INV-05）。</li>
 * </ul>
 */
package com.cmsteamwork.cms.media;
