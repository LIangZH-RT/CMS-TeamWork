package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.dto.ActorView;
import com.cmsteamwork.cms.article.dto.ArticleListItemView;
import com.cmsteamwork.cms.article.dto.ArticleView;
import com.cmsteamwork.cms.article.dto.CategoryBriefView;
import com.cmsteamwork.cms.article.dto.LatestEventView;
import com.cmsteamwork.cms.article.dto.LatestRejectionView;
import com.cmsteamwork.cms.article.dto.LatestUnpublishView;
import com.cmsteamwork.cms.article.dto.MediaRefView;
import com.cmsteamwork.cms.article.dto.TagBriefView;
import com.cmsteamwork.cms.article.dto.UserBriefView;
import com.cmsteamwork.cms.article.mapper.ArticleQueryMapper;
import com.cmsteamwork.cms.article.mapper.ArticleTrailMapper;
import com.cmsteamwork.cms.article.query.ArticleMediaRow;
import com.cmsteamwork.cms.article.query.ArticleRow;
import com.cmsteamwork.cms.article.query.ArticleSubmissionRow;
import com.cmsteamwork.cms.article.query.ArticleTagRow;
import com.cmsteamwork.cms.article.query.ArticleTrailRow;
import com.cmsteamwork.cms.article.query.StatusCountRow;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.common.enums.ArticleStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文章读侧（#6 列表、#8 详情，以及 #32 复用的按状态计数；<b>归属 C</b>）。
 *
 * <p>分三步，避免 N+1：
 * <ol>
 *   <li>一条 SQL 取当页文章（含分类名、作者名、{@code EXISTS(audit_log)}）；</li>
 *   <li>一条 SQL 取当页标签、一条取当页媒体（封面 / 音频的 MIME 与大小）；</li>
 *   <li>一条窗口函数 SQL 取当页「最近一次驳回或下架」、一条取「最近一次提交审核」。</li>
 * </ol>
 * 一页 20 篇固定 5 条 SQL，与页大小无关。
 *
 * <p><b>不可见即不存在</b>：详情查不到（不存在 / 已删除 / 不是本人 / 无 article:read:all）
 * 一律 {@code 40400}，不区分原因（BR-ISO-002、INV-09）。
 */
@Service
public class ArticleQueryService {

    private static final String MEDIA_URL_PREFIX = "/api/media/";

    private final ArticleQueryMapper queryMapper;
    private final ArticleTrailMapper trailMapper;

    public ArticleQueryService(ArticleQueryMapper queryMapper, ArticleTrailMapper trailMapper) {
        this.queryMapper = queryMapper;
        this.trailMapper = trailMapper;
    }

    /** #6 列表：分页 + 多维筛选 + 白名单排序，{@code total} 基于同一过滤条件（X-ISO-03）。 */
    public PageResult<ArticleListItemView> list(ArticleFilter filter, ArticleScopeResolver.Viewer viewer) {
        Long scope = viewer.ownerFilter();
        long total = queryMapper.count(filter, scope);
        if (total == 0) {
            return new PageResult<>(List.of(), filter.getPage(), filter.getPageSize(), 0);
        }

        List<ArticleRow> rows = queryMapper.selectPage(filter, scope, filter.offset(), filter.getPageSize());
        if (rows.isEmpty()) {
            return new PageResult<>(List.of(), filter.getPage(), filter.getPageSize(), total);
        }

        List<Long> ids = rows.stream().map(ArticleRow::getId).toList();
        Map<Long, List<TagBriefView>> tags = loadTags(ids);
        Map<Long, LatestEventView> events = loadLatestEvents(ids);
        Map<Long, ArticleSubmissionRow> submissions = loadSubmissions(ids);

        List<ArticleListItemView> items = new ArrayList<>(rows.size());
        for (ArticleRow row : rows) {
            ArticleSubmissionRow submission = submissions.get(row.getId());
            items.add(new ArticleListItemView(
                    row.getId(),
                    row.getTitle(),
                    row.getStatus(),
                    category(row),
                    tags.getOrDefault(row.getId(), List.of()),
                    new UserBriefView(row.getAuthorId(), row.getAuthorUsername()),
                    row.getUpdatedAt(),
                    submission == null ? null : submission.getSubmittedAt(),
                    row.getScheduledPublishTime(),
                    row.getPublishedAt(),
                    events.get(row.getId()),
                    ArticleActions.of(row.getStatus(), viewer.readAll(), Boolean.TRUE.equals(row.getHasTrail()))));
        }
        return new PageResult<>(items, filter.getPage(), filter.getPageSize(), total);
    }

    /** #8 详情。不在可见范围 → 404，不泄露「存在但不是你的」。 */
    public ArticleView detail(long articleId, ArticleScopeResolver.Viewer viewer) {
        ArticleRow row = queryMapper.selectDetail(articleId, viewer.ownerFilter());
        if (row == null) {
            throw ApiException.notFound();
        }
        return assembleDetail(row, viewer);
    }

    /** 写操作成功后回读（作用域固定为「本人」，不走管理员 scope）。 */
    public ArticleView detailOfOwner(long articleId, long authorId) {
        ArticleRow row = queryMapper.selectDetail(articleId, authorId);
        if (row == null) {
            throw ApiException.notFound();
        }
        return assembleDetail(row, new ArticleScopeResolver.Viewer(authorId, false));
    }

    /**
     * 按状态分组计数（#32 的取数口径，A 的接口复用本方法）。
     *
     * <p>返回<b>固定 6 个键</b>，没有数据的状态补 0：前端直接渲染六个标签页，不需要再判空。
     * 状态筛选条件会被忽略（计数本身就是按状态分组），其余筛选与归属条件生效。
     */
    public Map<String, Long> countByStatus(ArticleFilter filter, ArticleScopeResolver.Viewer viewer) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ArticleStatus status : ArticleStatus.values()) {
            counts.put(status.code(), 0L);
        }
        List<StatusCountRow> rows = queryMapper.countByStatus(filter.withoutStatus(), viewer.ownerFilter());
        for (StatusCountRow row : rows) {
            if (counts.containsKey(row.getStatus())) {
                counts.put(row.getStatus(), row.getTotal() == null ? 0L : row.getTotal());
            }
        }
        return counts;
    }

    private ArticleView assembleDetail(ArticleRow row, ArticleScopeResolver.Viewer viewer) {
        long articleId = row.getId();
        Map<Long, List<TagBriefView>> tags = loadTags(List.of(articleId));
        Map<Long, ArticleMediaRow> media = loadMedia(List.of(articleId));

        ArticleTrailRow rejection = trailMapper.selectLatestByAction(articleId, "REJECT");
        ArticleTrailRow unpublish = trailMapper.selectLatestByAction(articleId, "UNPUBLISH");
        Map<Long, ArticleSubmissionRow> submissions = loadSubmissions(List.of(articleId));
        ArticleSubmissionRow submission = submissions.get(articleId);

        // 轮次标识只对「管理员看待审核文章」有意义：其它状态 / 其它角色返回 null（api-spec §4.10）
        Long currentSubmissionId = null;
        if (viewer.readAll() && ArticleStatus.PENDING_REVIEW.code().equals(row.getStatus()) && submission != null) {
            currentSubmissionId = submission.getSubmissionId();
        }

        return new ArticleView(
                articleId,
                row.getTitle(),
                row.getContent(),
                row.getExcerpt(),
                mediaRef(row.getCoverMediaId(), media),
                mediaRef(row.getAudioMediaId(), media),
                category(row),
                tags.getOrDefault(articleId, List.of()),
                row.getScheduledPublishTime(),
                row.getStatus(),
                new UserBriefView(row.getAuthorId(), row.getAuthorUsername()),
                row.getPublishedAt(),
                row.getCreatedAt(),
                row.getUpdatedAt(),
                row.getVersion(),
                submission == null ? null : submission.getSubmittedAt(),
                rejection == null ? null : new LatestRejectionView(
                        rejection.getRejectCategory(), rejection.getReason(),
                        actor(rejection), rejection.getOperatedAt()),
                unpublish == null ? null : new LatestUnpublishView(
                        unpublish.getReason(), actor(unpublish), unpublish.getOperatedAt()),
                currentSubmissionId,
                ArticleActions.of(row.getStatus(), viewer.readAll(), Boolean.TRUE.equals(row.getHasTrail())));
    }

    private CategoryBriefView category(ArticleRow row) {
        if (row.getCategoryId() == null) {
            return null;
        }
        // 分类停用后文章照常返回名称（BR-TAX-008、决策 D7）：分类列只做展示，不参与可见性判断
        return new CategoryBriefView(row.getCategoryId(), row.getCategoryName());
    }

    private MediaRefView mediaRef(Long mediaId, Map<Long, ArticleMediaRow> media) {
        if (mediaId == null) {
            return null;
        }
        ArticleMediaRow row = media.get(mediaId);
        return new MediaRefView(mediaId, MEDIA_URL_PREFIX + mediaId,
                row == null ? null : row.getMimeType(),
                row == null ? null : row.getSizeBytes());
    }

    private ActorView actor(ArticleTrailRow row) {
        if ("SYSTEM".equals(row.getActorType())) {
            return new ActorView("SYSTEM", null, null);
        }
        return new ActorView("USER", row.getActorId(), row.getActorUsername());
    }

    private Map<Long, List<TagBriefView>> loadTags(Collection<Long> articleIds) {
        List<ArticleTagRow> rows = queryMapper.selectTags(articleIds);
        Map<Long, List<TagBriefView>> grouped = new HashMap<>();
        for (ArticleTagRow row : rows) {
            grouped.computeIfAbsent(row.getArticleId(), key -> new ArrayList<>())
                    .add(new TagBriefView(row.getTagId(), row.getName()));
        }
        return grouped;
    }

    private Map<Long, ArticleMediaRow> loadMedia(Collection<Long> articleIds) {
        List<ArticleMediaRow> rows = queryMapper.selectMedia(articleIds);
        Map<Long, ArticleMediaRow> indexed = new HashMap<>();
        for (ArticleMediaRow row : rows) {
            indexed.put(row.getMediaId(), row);
        }
        return indexed;
    }

    private Map<Long, LatestEventView> loadLatestEvents(Collection<Long> articleIds) {
        List<ArticleTrailRow> rows = trailMapper.selectLatestEvents(articleIds);
        Map<Long, LatestEventView> indexed = new HashMap<>();
        for (ArticleTrailRow row : rows) {
            LatestEventView view = new LatestEventView(
                    row.getAction(),
                    row.getOperatedAt(),
                    actor(row),
                    row.getRejectCategory(),
                    row.getReason());
            indexed.put(row.getArticleId(), view);
        }
        return indexed;
    }

    private Map<Long, ArticleSubmissionRow> loadSubmissions(Collection<Long> articleIds) {
        List<ArticleSubmissionRow> rows = trailMapper.selectLatestSubmissions(articleIds);
        Map<Long, ArticleSubmissionRow> indexed = new HashMap<>();
        for (ArticleSubmissionRow row : rows) {
            indexed.put(row.getArticleId(), row);
        }
        return indexed;
    }
}
