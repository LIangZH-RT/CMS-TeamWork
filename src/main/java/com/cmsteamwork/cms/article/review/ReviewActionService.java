package com.cmsteamwork.cms.article.review;

import com.cmsteamwork.cms.article.review.dto.ArticleStatusView;
import com.cmsteamwork.cms.article.review.dto.ReviewDecisionView;
import com.cmsteamwork.cms.article.review.port.AuditTrailGateway;
import com.cmsteamwork.cms.article.review.port.ReviewArticleGateway;
import com.cmsteamwork.cms.article.review.port.ReviewArticleSnapshot;
import com.cmsteamwork.cms.article.review.port.ReviewAuditEvent;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 单条审核动作（<b>归属 D</b>：#16 审核通过、#17 驳回、#18 下架）。
 *
 * <p>每个方法是一次完整流程操作，<b>状态、实际发布时间、留痕共同成功</b>（SRS §5.6）：
 * 由 {@code @Transactional} 保证，任一步失败整体回滚，不会出现「审核通过但没留痕」的中间状态
 * （BR-AUDIT-001、FR-AUDIT-001）。
 *
 * <p>固定的判定顺序（api-spec §2.3）：
 * <ol>
 *   <li><b>归属 / 存在性</b>：{@code SELECT ... FOR UPDATE} 取不到 → 404（管理员作用域是 ALL，
 *       这里的 404 等价于「文章不存在」；逻辑删除的文章视为不存在）；</li>
 *   <li><b>请求格式</b>：提交轮次、驳回类别、原因 / 意见 → 400；</li>
 *   <li><b>状态闸</b> → 409；<b>提交轮次</b> → 409（SRS §5.6）；</li>
 *   <li>写状态 + 写留痕。</li>
 * </ol>
 * 行锁是必要的：两名管理员同时审核同一篇时，只有先拿到锁的一方能看到「待审核」原状态，
 * 另一方在锁释放后读到的是新状态，返回 409，而不是重复生成审核结论（唯一键也会兜底）。
 *
 * <p>本类<b>不判权限</b>（切面判，404），也<b>不解析「发布」参数</b>——立即发布还是进入待发布
 * 只由文章自己的预定发布时间决定（BR-PUB-001、BR-PUB-003～005）。
 *
 * <p>状态迁移与留痕都经 {@code port/} 下的端口调用，实现归 G / C 与 H
 * （team-division.md §3.5 第 11 条；module-boundaries.md §3 第 4、5 条）。
 * 端口没有实现时本 Bean 无法装配——这是有意的阻塞，等所有者合入。
 *
 * <p>批量接口不是本类的自调用：{@code BatchReviewService} 在独立事务里调用<b>本 Bean</b>，
 * 走代理，{@code @Transactional} 才不会失效（architecture.md §6.5）。
 */
@Service
public class ReviewActionService {

    /** 状态代码（api-spec §4.1），与 {@code article.status} 库值逐字相同。 */
    private static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_SCHEDULED = "SCHEDULED";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String STATUS_UNPUBLISHED = "UNPUBLISHED";

    private final ReviewArticleGateway articleGateway;
    private final AuditTrailGateway auditTrailGateway;
    private final ReviewStandardService reviewStandardService;
    private final RejectCategoryService rejectCategoryService;
    private final Clock clock;

    public ReviewActionService(ReviewArticleGateway articleGateway,
                               AuditTrailGateway auditTrailGateway,
                               ReviewStandardService reviewStandardService,
                               RejectCategoryService rejectCategoryService,
                               Clock clock) {
        this.articleGateway = articleGateway;
        this.auditTrailGateway = auditTrailGateway;
        this.reviewStandardService = reviewStandardService;
        this.rejectCategoryService = rejectCategoryService;
        this.clock = clock;
    }

    /**
     * #16 审核通过（FR-REVIEW-002、api-spec §7.3）。
     *
     * <p>预定时间为空、已到达或已过 → 立即发布并写入 {@code published_at}（路径 #7）；
     * 预定时间在未来 → 待发布（路径 #8）。两条路径都关联本轮提交并记录审核标准版本。
     */
    @Transactional
    public ReviewDecisionView approve(long articleId, Long submissionId) {
        ReviewArticleSnapshot article = lockArticle(articleId);
        long submission = ReviewInput.requireSubmissionId(submissionId);
        requireStatus(article, STATUS_PENDING_REVIEW);
        requireCurrentSubmission(articleId, submission);

        int standardId = reviewStandardService.currentId();
        long actorId = currentActorId();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime scheduled = article.scheduledPublishTime();

        if (scheduled == null || !scheduled.isAfter(now)) {
            // 未设预定时间，或预定时间已到达 / 已过：立即发布，不顺延发布时间（BR-PUB-003、BR-PUB-005）
            transition(articleGateway.transitionToPublished(articleId, now));
            auditTrailGateway.append(ReviewAuditEvent.approvePublished(
                    articleId, actorId, standardId, now, submission));
            return new ReviewDecisionView(articleId, STATUS_PUBLISHED, now, scheduled);
        }

        // 预定时间在未来：进入待发布，实际发布时间不变（BR-PUB-004）
        transition(articleGateway.transitionToScheduled(articleId));
        auditTrailGateway.append(ReviewAuditEvent.approveScheduled(
                articleId, actorId, standardId, submission));
        return new ReviewDecisionView(articleId, STATUS_SCHEDULED, article.publishedAt(), scheduled);
    }

    /**
     * #17 驳回（FR-REVIEW-003、api-spec §7.4）。
     *
     * <p>类别必须在 8 类字典内，意见去空白后非空；两者任一不满足都不改动状态、不写留痕。
     */
    @Transactional
    public ArticleStatusView reject(long articleId, Long submissionId,
                                    String rejectCategory, String comment) {
        ReviewArticleSnapshot article = lockArticle(articleId);
        long submission = ReviewInput.requireSubmissionId(submissionId);
        String category = requireRejectCategory(rejectCategory);
        String reason = ReviewInput.requireReason(comment, "comment");
        requireStatus(article, STATUS_PENDING_REVIEW);
        requireCurrentSubmission(articleId, submission);

        int standardId = reviewStandardService.currentId();
        transition(articleGateway.transitionToRejected(articleId));
        auditTrailGateway.append(ReviewAuditEvent.reject(
                articleId, currentActorId(), standardId, category, reason, submission));
        return new ArticleStatusView(articleId, STATUS_REJECTED);
    }

    /**
     * #18 下架（FR-REVIEW-004、api-spec §7.5）。
     *
     * <p>只有「已发布」可以下架；下架保留上次 {@code published_at}，前台与媒体出口立即失效
     * （SRS §5.5、BR-MEDIA-003）。下架没有提交轮次——它不是对某一轮待审核内容的结论。
     */
    @Transactional
    public ArticleStatusView unpublish(long articleId, String reasonText) {
        ReviewArticleSnapshot article = lockArticle(articleId);
        String reason = ReviewInput.requireReason(reasonText, "reason");
        requireStatus(article, STATUS_PUBLISHED);

        int standardId = reviewStandardService.currentId();
        transition(articleGateway.transitionToUnpublished(articleId));
        auditTrailGateway.append(ReviewAuditEvent.unpublish(articleId, currentActorId(), standardId, reason));
        return new ArticleStatusView(articleId, STATUS_UNPUBLISHED);
    }

    /**
     * 锁定文章；不存在或已逻辑删除 → 404（与「无权限 / 不是你的资源」同一响应体，INV-09）。
     */
    private ReviewArticleSnapshot lockArticle(long articleId) {
        ReviewArticleSnapshot article = articleGateway.lock(articleId);
        if (article == null) {
            throw ApiException.notFound();
        }
        return article;
    }

    private void requireStatus(ReviewArticleSnapshot article, String expected) {
        if (!expected.equals(article.status())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
    }

    /**
     * 迁移失败说明状态在锁外被并发改走：按 SRS §5.6 返回 409，
     * 此时请求者本来就看得到这篇文章，409 不泄露新信息。
     */
    private void transition(boolean applied) {
        if (!applied) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
    }

    /**
     * 提交轮次保护（SRS §5.6、BR-AUDIT-005）：请求里的轮次必须等于当前轮次。
     *
     * <p>不等于时返回 {@code 409 40901}，状态、审核结论与留痕都不变化——旧页面不能审核新一轮内容。
     */
    private void requireCurrentSubmission(long articleId, long requestedSubmissionId) {
        Long currentSubmissionId = auditTrailGateway.currentSubmissionId(articleId);
        if (currentSubmissionId == null || currentSubmissionId != requestedSubmissionId) {
            throw new ApiException(ErrorCode.SUBMISSION_STALE);
        }
    }

    /** 驳回类别必须是字典里的 8 类之一（BR-CONTENT-005 → 400 40011）。 */
    private String requireRejectCategory(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank()) {
            throw new ApiException(ErrorCode.REJECT_CATEGORY_INVALID);
        }
        String category = rawCategory.trim();
        if (!rejectCategoryService.exists(category)) {
            throw new ApiException(ErrorCode.REJECT_CATEGORY_INVALID);
        }
        return category;
    }

    private long currentActorId() {
        return CurrentUserHolder.require().userId();
    }
}
