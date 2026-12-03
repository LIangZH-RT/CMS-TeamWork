package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 编辑文章请求（api-spec §6.4、openapi {@code ArticleUpdateRequest}）。
 *
 * <p><b>全量替换</b>：{@code excerpt} 省略视为 {@code ""}，{@code tag_ids} 省略视为清空，
 * {@code cover_media_id} / {@code audio_media_id} 省略或 {@code null} 视为移除引用，
 * {@code scheduled_publish_time} 为 {@code null} 表示不设预定时间。
 *
 * <p>{@code expected_version} 必填：它是编辑页加载时拿到的 {@code Article.version}，
 * 与当前版本不一致返回 {@code 409 VERSION_CONFLICT}（40907）。
 */
public record ArticleUpdateRequest(
        String title,
        String content,
        String excerpt,
        Integer expectedVersion,
        Long categoryId,
        List<Long> tagIds,
        Long coverMediaId,
        Long audioMediaId,
        LocalDateTime scheduledPublishTime) {
}
