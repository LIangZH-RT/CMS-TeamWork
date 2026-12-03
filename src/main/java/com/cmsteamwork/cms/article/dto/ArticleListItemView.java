package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台文章列表项（api-spec §4.11）。<b>不含正文与媒体文件</b>：列表只给定位信息与状态，
 * 正文只在详情返回，避免一页 20 篇正文带来的无谓传输。
 */
public record ArticleListItemView(
        Long id,
        String title,
        String status,
        CategoryBriefView category,
        List<TagBriefView> tags,
        UserBriefView author,
        LocalDateTime updatedAt,
        LocalDateTime submittedAt,
        LocalDateTime scheduledPublishTime,
        LocalDateTime publishedAt,
        LatestEventView latestEvent,
        List<String> allowedActions) {
}
