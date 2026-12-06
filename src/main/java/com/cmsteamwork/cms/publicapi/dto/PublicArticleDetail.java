package com.cmsteamwork.cms.publicapi.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 公开详情（api-spec §4.14），在列表项字段基础上加 {@code content} 与 {@code audio_url}。
 *
 * <p>继承方式选「组合字段 + 静态工厂」而不是 {@code allOf} 之类的运行期技巧：
 * 详情与列表的差别只有两列，写成显式 record 后，多一个白名单字段就必须同时改两处，
 * 评审时看得见。
 */
public record PublicArticleDetail(
        Long id,
        String title,
        String excerpt,
        String coverUrl,
        CategoryBrief category,
        List<TagBrief> tags,
        LocalDateTime publishedAt,
        String content,
        String audioUrl) {

    public static PublicArticleDetail from(PublicArticleListItem base, String content, String audioUrl) {
        return new PublicArticleDetail(base.id(), base.title(), base.excerpt(), base.coverUrl(),
                base.category(), base.tags(), base.publishedAt(), content, audioUrl);
    }
}
