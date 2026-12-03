package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 创建文章草稿请求（api-spec §6.2、openapi {@code ArticleCreateRequest}）。
 *
 * <p>这里<b>没有</b> {@code status} / {@code author_id} / {@code published_at} 等系统字段：
 * 请求带上它们会被全局 Jackson 配置判为未知字段并返回 {@code 400 FIELD_NOT_WRITABLE}
 * （X-STATE-01、TU-13）。创建时也<b>没有</b> {@code cover_media_id} / {@code audio_media_id}：
 * 媒体上传必须指定已存在的文章，所以先建草稿、再上传、最后在 #9 关联（api-spec §6.2）。
 */
public record ArticleCreateRequest(
        String title,
        String content,
        String excerpt,
        Long categoryId,
        List<Long> tagIds,
        LocalDateTime scheduledPublishTime) {
}
