package com.cmsteamwork.cms.article.dto;

/**
 * 媒体引用（api-spec §4.8）：封面 / 音频在文章响应里的形态。
 *
 * <p>{@code url} 是站内相对地址 {@code /api/media/{media_id}}，是否可读由媒体出口按文章状态判定
 * （FR-MEDIA-002），本字段不附带任何访问凭证。
 */
public record MediaRefView(Long mediaId, String url, String mimeType, Long size) {
}
