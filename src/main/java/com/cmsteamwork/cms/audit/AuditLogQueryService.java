package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.audit.dto.AuditActorView;
import com.cmsteamwork.cms.audit.dto.AuditLogView;
import com.cmsteamwork.cms.audit.dto.ScheduleChangeView;
import com.cmsteamwork.cms.audit.mapper.AuditLogQueryMapper;
import com.cmsteamwork.cms.audit.query.AuditLogRow;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.enums.ActorType;
import com.cmsteamwork.cms.common.enums.AuditAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * #19 文章留痕查询（<b>归属 H</b>，api-spec §8.1、FR-AUDIT-002）。
 *
 * <p>两段式：
 * <ol>
 *   <li><b>可见性</b>：读 {@code article} 一行，归属拦截器按当前 scope 追加条件。
 *       查不到就 404——「不存在」「他人文章」「已删除」对外完全一致（INV-09、BR-ISO-001）；</li>
 *   <li><b>留痕</b>：按 {@code (article_id, created_at, id)} 正序返回全部行，不分页。</li>
 * </ol>
 *
 * <p>留痕表没有任何修改或删除入口（BR-AUDIT-001、INV-04），本服务也只读。
 */
@Service
public class AuditLogQueryService {

    private final AuditLogQueryMapper queryMapper;

    public AuditLogQueryService(AuditLogQueryMapper queryMapper) {
        this.queryMapper = queryMapper;
    }

    @Transactional(readOnly = true)
    public List<AuditLogView> listByArticle(long articleId) {
        Long visibleArticleId = queryMapper.selectVisibleArticleId(articleId);
        if (visibleArticleId == null) {
            throw ApiException.notFound();
        }

        List<AuditLogRow> rows = queryMapper.selectByArticle(articleId);
        List<AuditLogView> views = new ArrayList<>(rows.size());
        for (AuditLogRow row : rows) {
            views.add(toView(row));
        }
        return views;
    }

    private AuditLogView toView(AuditLogRow row) {
        AuditAction action = AuditAction.valueOf(row.getAction());
        ActorType actorType = ActorType.valueOf(row.getActorType());
        AuditActorView operator = new AuditActorView(
                actorType,
                actorType == ActorType.USER ? row.getActorId() : null,
                actorType == ActorType.USER ? row.getActorUsername() : null);

        ScheduleChangeView scheduleChange = row.getScheduleFrom() == null && row.getScheduleTo() == null
                ? null
                : new ScheduleChangeView(row.getScheduleFrom(), row.getScheduleTo());

        return new AuditLogView(
                row.getId(),
                row.getArticleId(),
                action,
                operator,
                row.getOperatedAt(),
                row.getReason(),
                row.getRejectCategory(),
                row.getReviewStandardVersion(),
                row.getPublishedAt(),
                scheduleChange,
                row.getRelatedApprovalId(),
                row.getRelatedSubmissionId());
    }
}
