package com.cmsteamwork.cms.publicapi.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 公开列表项（api-spec §4.14）。<b>这个 record 里没有 author_id / status / 任何内部字段。</b>
 *
 * <p>「不泄露」在这里是结构性事实而不是纪律：字段不存在，序列化就写不出来；即便
 * Mapper 多查了几列，组装的这一行就是白名单本身（SRS §8.2）。
 *
 * @param coverUrl {@code /api/media/{id}} 或 {@code null}（无封面）
 */
public record PublicArticleListItem(
        Long id,
        String title,
        String excerpt,
        String coverUrl,
        CategoryBrief category,
        List<TagBrief> tags,
        LocalDateTime publishedAt) {
}
