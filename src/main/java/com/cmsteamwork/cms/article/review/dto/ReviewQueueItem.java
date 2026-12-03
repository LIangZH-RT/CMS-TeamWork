package com.cmsteamwork.cms.article.review.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审核队列项（<b>归属 D</b>，api-spec §4.12 {@code ReviewQueueItem}）。
 *
 * <p>字段与接口契约逐项对应：{@code submitted_at} 取本轮「提交审核」留痕的时间，
 * {@code current_submission_id} 就是那条留痕的 ID（审核通过 / 驳回必须原样带回）。
 * 只给审核页需要的字段，不含正文——正文与媒体由 #8 文章详情查看（api-spec §7.1）。
 */
public record ReviewQueueItem(long id,
                              String title,
                              ReviewAuthor author,
                              ReviewCategory category,
                              List<ReviewTag> tags,
                              LocalDateTime submittedAt,
                              LocalDateTime scheduledPublishTime,
                              long currentSubmissionId) {
}
