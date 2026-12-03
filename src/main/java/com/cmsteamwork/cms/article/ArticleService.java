package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.content.ContentCheckResult;
import com.cmsteamwork.cms.article.content.MarkdownContentValidator;
import com.cmsteamwork.cms.article.dto.ArticleCreateRequest;
import com.cmsteamwork.cms.article.dto.ArticleUpdateRequest;
import com.cmsteamwork.cms.article.dto.ArticleView;
import com.cmsteamwork.cms.article.dto.BatchDeleteRequest;
import com.cmsteamwork.cms.article.entity.ArticleEntity;
import com.cmsteamwork.cms.article.mapper.ArticleQueryMapper;
import com.cmsteamwork.cms.article.mapper.ArticleTrailMapper;
import com.cmsteamwork.cms.article.query.ArticleRow;
import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.dto.BatchItemResult;
import com.cmsteamwork.cms.common.dto.BatchResult;
import com.cmsteamwork.cms.common.enums.ArticleStatus;
import com.cmsteamwork.cms.media.MediaRefService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 文章内容写侧：#7 创建、#9 编辑、#10 删除草稿、#42 批量删除（<b>归属 C</b>）。
 *
 * <p>三条贯穿本类的规则：
 * <ol>
 *   <li><b>内容与状态分离</b>：本类只写内容字段，从不写 {@code status}（X-STATE-01、INV-01）；</li>
 *   <li><b>归属先于一切</b>：每条路径先按 {@code id + author_id} 取行，取不到就是 404，
 *       管理员因为没有 {@code article:create/update/delete} 权限在切面处就已 404（BR-007、BR-ISO-001）；</li>
 *   <li><b>事务边界在 Service</b>：文章行、标签关联、媒体引用三者同事务，任何一步失败整体回滚，
 *       不会出现「内容存了但引用没同步」的半截状态（FR-MEDIA-001、BR-MEDIA-008）。</li>
 * </ol>
 *
 * <p>校验优先级按 api-spec §2.3 的固定顺序落：<b>404 归属 → 400 请求格式（含正文结构）→
 * 409 状态 → 400 依赖存储的内容校验 → 409 版本</b>。其中「状态冲突优先于版本冲突」是显式要求
 * （两个标签页同时编辑的场景）；「请求格式 400 先于状态 409」对应 §2.3 第 4、5 步。
 */
@Service
public class ArticleService {

    /** 可编辑内容的状态（BR-002、BR-003、BR-009）。 */
    private static final Set<String> EDITABLE_STATUSES =
            Set.of(ArticleStatus.DRAFT.code(), ArticleStatus.REJECTED.code(), ArticleStatus.UNPUBLISHED.code());

    private static final int MAX_TITLE_CODE_POINTS = 200;
    private static final int MAX_EXCERPT_CODE_POINTS = 500;
    private static final int MAX_BATCH_SIZE = 50;

    private final ArticleRepository repository;
    private final ArticleQueryService queryService;
    private final ArticleQueryMapper queryMapper;
    private final ArticleTrailMapper trailMapper;
    private final ArticleTaxonomyGateway taxonomyGateway;
    private final MediaRefService mediaRefService;
    private final MarkdownContentValidator contentValidator;
    private final Clock clock;
    private final TransactionTemplate requiresNewTransaction;

    public ArticleService(ArticleRepository repository,
                          ArticleQueryService queryService,
                          ArticleQueryMapper queryMapper,
                          ArticleTrailMapper trailMapper,
                          ArticleTaxonomyGateway taxonomyGateway,
                          MediaRefService mediaRefService,
                          MarkdownContentValidator contentValidator,
                          Clock clock,
                          PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.queryService = queryService;
        this.queryMapper = queryMapper;
        this.trailMapper = trailMapper;
        this.taxonomyGateway = taxonomyGateway;
        this.mediaRefService = mediaRefService;
        this.contentValidator = contentValidator;
        this.clock = clock;
        // 批量删除要求「逐条独立事务」（BR-BATCH-003）：用 REQUIRES_NEW 的模板而非同类自调用，
        // 同类自调用不会经过代理，@Transactional 不生效（team-division §3.5 第 13 条）。
        this.requiresNewTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * #7 创建草稿。状态固定 {@code DRAFT}、作者固定当前用户，均不接受请求传入
     * （请求带系统字段会被全局 Jackson 配置判为 400 FIELD_NOT_WRITABLE）。
     */
    @Transactional
    public ArticleView create(ArticleCreateRequest request) {
        CurrentUser user = CurrentUserHolder.require();

        String title = requireTitle(request.title());
        String content = requireContent(request.content());
        String excerpt = normalizeExcerpt(request.excerpt());
        if (request.categoryId() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        List<Long> tagIds = normalizeTagIds(request.tagIds());

        ContentCheckResult check = contentValidator.validate(content);
        if (check.hasViolation()) {
            throw new ApiException(ErrorCode.CONTENT_REJECTED, check.fieldErrors());
        }
        // 创建时文章还没有任何媒体，正文出现图片引用一定不合法（api-spec §6.0 规则 3）
        if (!check.inlineMediaIds().isEmpty()) {
            throw new ApiException(ErrorCode.MEDIA_REFERENCE_INVALID);
        }
        taxonomyGateway.requireSelectableCategory(request.categoryId());
        taxonomyGateway.requireExistingTags(tagIds);

        ArticleEntity entity = new ArticleEntity();
        entity.setAuthorId(user.userId());
        entity.setCategoryId(request.categoryId());
        entity.setTitle(title);
        entity.setExcerpt(excerpt);
        entity.setContent(content);
        // 预定发布时间由内容编辑在创建时设置（SRS §5.5、api-spec §6.2 请求体）。
        // schema.md §4.4 的标题写「只经 G 的状态机写」，与上述两份文档冲突；
        // 这里按 SRS / api-spec 实现，冲突已在 #22 评审的重提 PR 描述里标注，待 A 裁决。
        entity.setScheduledPublishTime(request.scheduledPublishTime());
        entity.setStatus(ArticleStatus.DRAFT);
        entity.setVersion(0);

        long articleId = repository.insertDraft(entity);
        taxonomyGateway.replaceTags(articleId, tagIds);
        return queryService.detailOfOwner(articleId, user.userId());
    }

    /**
     * #9 编辑（全量替换 + 乐观锁 + 媒体关联同步）。
     *
     * <p>媒体引用的落库顺序是硬约束（api-spec §6.0.1 规则 2）：
     * 先更新 article 的 {@code cover_media_id} / {@code audio_media_id}，再调
     * {@link MediaRefService#syncReferences}。反过来会先删旧媒体行、撞上 article 的外键。
     */
    @Transactional
    public ArticleView update(long articleId, ArticleUpdateRequest request) {
        CurrentUser user = CurrentUserHolder.require();

        ArticleRow current = queryMapper.selectDetail(articleId, user.userId());
        if (current == null) {
            throw ApiException.notFound();
        }

        // 请求格式校验（api-spec §2.3 第 4 步）：参数与正文结构的错误先于状态闸，
        // 否则「待审核 + 空标题」会返回 409，与 #22 评审意见第 6 条指出的口径不符。
        if (request.expectedVersion() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }

        String title = requireTitle(request.title());
        String content = requireContent(request.content());
        String excerpt = normalizeExcerpt(request.excerpt());
        if (request.categoryId() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        List<Long> tagIds = normalizeTagIds(request.tagIds());

        ContentCheckResult check = contentValidator.validate(content);
        if (check.hasViolation()) {
            throw new ApiException(ErrorCode.CONTENT_REJECTED, check.fieldErrors());
        }

        // 状态闸（api-spec §2.3 第 5 步）：资源可见且请求体合法之后才判状态
        if (!EDITABLE_STATUSES.contains(current.getStatus())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }

        // 依赖存储的内容校验（api-spec §2.3 第 6 步）：分类是否可选、标签是否存在
        taxonomyGateway.requireSelectableCategory(request.categoryId());
        taxonomyGateway.requireExistingTags(tagIds);

        ArticleEntity patch = new ArticleEntity();
        patch.setId(articleId);
        patch.setAuthorId(user.userId());
        patch.setCategoryId(request.categoryId());
        patch.setTitle(title);
        patch.setExcerpt(excerpt);
        patch.setContent(content);
        patch.setCoverMediaId(request.coverMediaId());
        patch.setAudioMediaId(request.audioMediaId());
        // 同 create：预定发布时间按 SRS §5.5 / api-spec §6.4 由编辑设置（schema.md §4.4 标题待裁决）
        patch.setScheduledPublishTime(request.scheduledPublishTime());
        patch.setUpdatedAt(LocalDateTime.now(clock));

        int updated = repository.updateContent(patch, request.expectedVersion());
        if (updated == 0) {
            // 0 行有两种可能：并发提交改了状态，或另一个标签页先保存改了版本。状态优先。
            ArticleRow latest = queryMapper.selectDetail(articleId, user.userId());
            if (latest == null) {
                throw ApiException.notFound();
            }
            if (!EDITABLE_STATUSES.contains(latest.getStatus())) {
                throw new ApiException(ErrorCode.STATE_CONFLICT);
            }
            throw new ApiException(ErrorCode.VERSION_CONFLICT);
        }

        mediaRefService.syncReferences(articleId, request.coverMediaId(), request.audioMediaId(),
                check.inlineMediaIds());
        taxonomyGateway.replaceTags(articleId, tagIds);
        return queryService.detailOfOwner(articleId, user.userId());
    }

    /**
     * #10 删除草稿。判定顺序与 api-spec §6.5 的错误清单一致：
     * 404 → 409 非草稿 → 409 有留痕 → 400 缺确认。
     */
    @Transactional
    public void delete(long articleId, Boolean confirm) {
        deleteInternal(articleId, CurrentUserHolder.require(), confirm);
    }

    /**
     * #42 批量删除草稿：每个 ID 独立事务，逐条结果见 {@link BatchResult}。
     *
     * <p>批量大小按<b>去重后</b>计算：1～50。他人草稿与不存在同为 40400（BR-BATCH-004）。
     * 请求体层面的错误（含 {@code article_ids} 里有 {@code null}）是<b>整体 400</b>，
     * 一条都不执行（api-spec §6.5.1 把 {@code PARAM_INVALID} 列在整体错误里）。
     */
    public BatchResult batchDelete(BatchDeleteRequest request) {
        CurrentUser user = CurrentUserHolder.require();

        List<Long> requestedIds = request.articleIds() == null ? List.of() : request.articleIds();
        for (Long articleId : requestedIds) {
            if (articleId == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
        }

        List<Long> uniqueIds = new ArrayList<>(new LinkedHashSet<>(requestedIds));
        if (uniqueIds.isEmpty() || uniqueIds.size() > MAX_BATCH_SIZE) {
            throw new ApiException(ErrorCode.BATCH_SIZE_INVALID);
        }
        if (!Boolean.TRUE.equals(request.confirm())) {
            throw new ApiException(ErrorCode.CONFIRM_REQUIRED);
        }

        List<BatchItemResult> results = new ArrayList<>(uniqueIds.size());
        for (Long articleId : uniqueIds) {
            try {
                requiresNewTransaction.execute(status -> {
                    deleteInternal(articleId, user, Boolean.TRUE);
                    return null;
                });
                results.add(BatchItemResult.ok(articleId));
            } catch (ApiException ex) {
                results.add(BatchItemResult.failed(articleId,
                        ex.getErrorCode().code(), ex.getErrorCode().message()));
            } catch (RuntimeException ex) {
                results.add(BatchItemResult.failed(articleId,
                        ErrorCode.INTERNAL_ERROR.code(), ErrorCode.INTERNAL_ERROR.message()));
            }
        }
        return BatchResult.of(results);
    }

    /**
     * 单篇删除的实际执行体。不加 {@code @Transactional}：事务由调用方提供
     * （{@link #delete} 的注解，或批量里的 {@link TransactionTemplate}），避免自调用失效。
     */
    private void deleteInternal(long articleId, CurrentUser user, Boolean confirm) {
        ArticleRow row = queryMapper.selectDetail(articleId, user.userId());
        if (row == null) {
            throw ApiException.notFound();
        }
        if (!ArticleStatus.DRAFT.code().equals(row.getStatus())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
        // 撤回过的草稿状态仍是 DRAFT，但有留痕 → 40903（BR-DEL-001、TU-15）
        if (trailMapper.countByArticle(articleId) > 0) {
            throw new ApiException(ErrorCode.ARTICLE_HAS_AUDIT_TRAIL);
        }
        if (!Boolean.TRUE.equals(confirm)) {
            throw new ApiException(ErrorCode.CONFIRM_REQUIRED);
        }

        int deleted = repository.softDeleteDraft(articleId, user.userId());
        if (deleted == 0) {
            // 并发：读到时是草稿，写时已被提交或已被删除
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
        taxonomyGateway.replaceTags(articleId, List.of());
        mediaRefService.deleteAllForArticle(articleId);
    }

    private String requireTitle(String raw) {
        if (raw == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        String title = raw.trim();
        if (title.isEmpty() || title.codePointCount(0, title.length()) > MAX_TITLE_CODE_POINTS) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return title;
    }

    private String requireContent(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        if (raw.getBytes(StandardCharsets.UTF_8).length > MarkdownContentValidator.MAX_CONTENT_BYTES) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return raw;
    }

    private String normalizeExcerpt(String raw) {
        String excerpt = raw == null ? "" : raw;
        if (excerpt.codePointCount(0, excerpt.length()) > MAX_EXCERPT_CODE_POINTS) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return excerpt;
    }

    private List<Long> normalizeTagIds(List<Long> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>(raw.size());
        for (Long tagId : raw) {
            if (tagId == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
            unique.add(tagId);
        }
        return List.copyOf(unique);
    }
}
