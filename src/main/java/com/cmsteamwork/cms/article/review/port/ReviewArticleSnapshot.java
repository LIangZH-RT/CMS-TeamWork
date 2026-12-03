package com.cmsteamwork.cms.article.review.port;

import java.time.LocalDateTime;

/**
 * 审核流在行锁内读到的文章快照（<b>端口 DTO，归属 D</b>）。
 *
 * <p>只含状态迁移需要的四列：状态、预定发布时间、实际发布时间。标题、正文等内容字段
 * <b>刻意不读</b>——审核接口的 DTO 与查询里都没有内容字段，管理员不能改内容（INV-03、BR-007）。
 *
 * <p>状态用 {@code String} 而不是共享枚举：枚举归 H 的 {@code common/enums}，尚未合入；
 * 本端口不复制对方的类型（team-division.md §3.5 第 11 条）。取值域见 api-spec §4.1。
 *
 * @param id                  文章 ID
 * @param status              当前状态代码，如 {@code PENDING_REVIEW}
 * @param scheduledPublishTime 预定发布时间；{@code null} 表示未设
 * @param publishedAt         本次实际发布时间；从未发布为 {@code null}
 */
public record ReviewArticleSnapshot(long id,
                                    String status,
                                    LocalDateTime scheduledPublishTime,
                                    LocalDateTime publishedAt) {
}
