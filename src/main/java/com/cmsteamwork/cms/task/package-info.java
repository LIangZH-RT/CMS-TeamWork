/**
 * 后台任务（<b>归属 E</b>）。
 *
 * <p>本包暂为空，由 E 落地：到期自动发布（FR-PUBLISH-002）与媒体清理三类任务
 * （FR-MEDIA-003、BR-MEDIA-004）。
 *
 * <p>B 已在 {@code SchedulingConfig} 打开 {@code @EnableScheduling}（否则 {@code @Scheduled}
 * 静默不执行），扫描间隔取 {@code cms.publish.scan-interval}。
 * 注意：任务改状态也必须走 G 的状态机，不能绕过状态机直接写 {@code article.status}（INV-01）。
 */
package com.cmsteamwork.cms.task;
