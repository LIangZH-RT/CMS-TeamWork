package com.cmsteamwork.cms.article.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台文章详情 {@code Article}（api-spec §4.10、openapi {@code Article}）。
 *
 * <p>字段分三类，前端不得把第二、三类当可写字段回传：
 * <ol>
 *   <li>内容字段（title / content / excerpt / cover / audio / category / tags / scheduled_publish_time）；</li>
 *   <li>系统字段（status / author / published_at / created_at / updated_at / version / submitted_at）；</li>
 *   <li>留痕派生字段（latest_rejection / latest_unpublish / current_submission_id / allowed_actions），
 *       不存回文章记录，以 {@code audit_log} 为唯一事实来源（SRS §7.2（3））。</li>
 * </ol>
 */
public record ArticleView(
        Long id,
        String title,
        String content,
        String excerpt,
        MediaRefView cover,
        MediaRefView audio,
        CategoryBriefView category,
        List<TagBriefView> tags,
        LocalDateTime scheduledPublishTime,
        String status,
        UserBriefView author,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Integer version,
        LocalDateTime submittedAt,
        LatestRejectionView latestRejection,
        LatestUnpublishView latestUnpublish,
        Long currentSubmissionId,
        List<String> allowedActions) {
}
