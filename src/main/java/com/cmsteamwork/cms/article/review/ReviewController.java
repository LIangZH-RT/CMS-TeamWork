package com.cmsteamwork.cms.article.review;

import com.cmsteamwork.cms.article.review.dto.ApproveRequest;
import com.cmsteamwork.cms.article.review.dto.ArticleStatusView;
import com.cmsteamwork.cms.article.review.dto.BatchApproveRequest;
import com.cmsteamwork.cms.article.review.dto.BatchResult;
import com.cmsteamwork.cms.article.review.dto.BatchUnpublishRequest;
import com.cmsteamwork.cms.article.review.dto.PageResult;
import com.cmsteamwork.cms.article.review.dto.RejectCategoryItem;
import com.cmsteamwork.cms.article.review.dto.RejectRequest;
import com.cmsteamwork.cms.article.review.dto.ReviewDecisionView;
import com.cmsteamwork.cms.article.review.dto.ReviewQueueItem;
import com.cmsteamwork.cms.article.review.dto.ReviewStandardView;
import com.cmsteamwork.cms.article.review.dto.UnpublishRequest;
import com.cmsteamwork.cms.article.review.entity.RejectCategoryEntity;
import com.cmsteamwork.cms.article.review.entity.ReviewStandardEntity;
import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 审核接口 #14～#18、#40、#41（<b>归属 D</b>，api-spec §7）。
 *
 * <p>权限点（api-spec §3.4，每个方法都必须声明，否则启动失败 BR-RBAC-003）：
 * <ul>
 *   <li>{@code review:queue}：#14 队列、#15 审核标准与驳回类别；</li>
 *   <li>{@code review:approve}：#16 审核通过、#40 批量审核通过；</li>
 *   <li>{@code review:reject}：#17 驳回（本期不提供批量驳回，BR-BATCH-001）；</li>
 *   <li>{@code review:unpublish}：#18 下架、#41 批量下架。</li>
 * </ul>
 * 内容编辑没有这些权限点，调用时由 {@code PermissionAspect} 返回与「资源不存在」逐字节一致的 404
 * （SRS §4.4、INV-09），因此本类不做任何角色判断。
 *
 * <p><b>审核接口不接收任何内容字段</b>：请求 DTO 里只有轮次、类别、意见、原因（INV-03、BR-007）。
 * 管理员看正文与关联媒体用 #8 文章详情（C 负责），审核页不得出现正文编辑控件。
 *
 * <p>写接口都是 {@code POST}，由 {@code CsrfInterceptor} 校验 {@code X-XSRF-TOKEN}（api-spec §2.2）。
 *
 * <p><b>TODO(H)</b>：按 architecture.md §5.7 与 api-spec §17，#16～#18、#40、#41 这五个写接口
 * 要加 {@code @OperationLog}（module = {@code REVIEW}）。该注解由 H 定义，等 H 的 PR 合并后在这里补上；
 * 业务留痕（{@code audit_log}）与操作日志是两套记录，不能互相替代（决策 D8）。
 */
@RestController
public class ReviewController {

    private final ReviewQueueService reviewQueueService;
    private final ReviewStandardService reviewStandardService;
    private final RejectCategoryService rejectCategoryService;
    private final ReviewActionService reviewActionService;
    private final BatchReviewService batchReviewService;

    public ReviewController(ReviewQueueService reviewQueueService,
                            ReviewStandardService reviewStandardService,
                            RejectCategoryService rejectCategoryService,
                            ReviewActionService reviewActionService,
                            BatchReviewService batchReviewService) {
        this.reviewQueueService = reviewQueueService;
        this.reviewStandardService = reviewStandardService;
        this.rejectCategoryService = rejectCategoryService;
        this.reviewActionService = reviewActionService;
        this.batchReviewService = batchReviewService;
    }

    /**
     * #14 审核队列（api-spec §7.1）。固定按提交时间升序，先提交先审；
     * 支持分类、标签交集、归属编辑与标题关键字筛选。
     */
    @GetMapping("/api/reviews/queue")
    @RequiresPermission("review:queue")
    public ApiResponse<PageResult<ReviewQueueItem>> queue(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(value = "category_id", required = false) Long categoryId,
            @RequestParam(value = "tag_ids", required = false) List<Long> tagIds,
            @RequestParam(value = "author_id", required = false) Long authorId,
            @RequestParam(value = "title", required = false) String title) {
        return ApiResponse.ok(reviewQueueService.queue(page, pageSize, categoryId, tagIds, authorId, title));
    }

    /** #15 当前审核标准与 8 个驳回类别（api-spec §7.2），供审核页展示。 */
    @GetMapping("/api/reviews/standard")
    @RequiresPermission("review:queue")
    public ApiResponse<ReviewStandardView> standard() {
        ReviewStandardEntity standard = reviewStandardService.current();
        List<RejectCategoryItem> categories = new ArrayList<>();
        for (RejectCategoryEntity entity : rejectCategoryService.listAll()) {
            categories.add(new RejectCategoryItem(entity.getCode(), entity.getLabel()));
        }
        return ApiResponse.ok(new ReviewStandardView(standard.getVersionCode(), categories));
    }

    /**
     * #16 审核通过（api-spec §7.3）。必须在 {@code submission_id} 里带回管理员实际查看的轮次；
     * 立即发布还是进入待发布由文章自己的预定发布时间决定。
     */
    @PostMapping("/api/articles/{id}/approve")
    @RequiresPermission("review:approve")
    public ApiResponse<ReviewDecisionView> approve(@PathVariable("id") long id,
                                                   @RequestBody(required = false) ApproveRequest request) {
        return ApiResponse.ok(reviewActionService.approve(id, request == null ? null : request.submissionId()));
    }

    /** #17 驳回（api-spec §7.4）：类别与意见都必填，失败时状态与留痕都不变。 */
    @PostMapping("/api/articles/{id}/reject")
    @RequiresPermission("review:reject")
    public ApiResponse<ArticleStatusView> reject(@PathVariable("id") long id,
                                                 @RequestBody(required = false) RejectRequest request) {
        return ApiResponse.ok(reviewActionService.reject(id,
                request == null ? null : request.submissionId(),
                request == null ? null : request.rejectCategory(),
                request == null ? null : request.comment()));
    }

    /** #18 下架（api-spec §7.5）：只有已发布可以下架，原因必填。 */
    @PostMapping("/api/articles/{id}/unpublish")
    @RequiresPermission("review:unpublish")
    public ApiResponse<ArticleStatusView> unpublish(@PathVariable("id") long id,
                                                    @RequestBody(required = false) UnpublishRequest request) {
        return ApiResponse.ok(reviewActionService.unpublish(id, request == null ? null : request.reason()));
    }

    /** #40 批量审核通过（api-spec §7.6）：逐条独立事务，整体始终 200。 */
    @PostMapping("/api/reviews/batch-approve")
    @RequiresPermission("review:approve")
    public ApiResponse<BatchResult> batchApprove(@RequestBody(required = false) BatchApproveRequest request) {
        return ApiResponse.ok(batchReviewService.batchApprove(request));
    }

    /** #41 批量下架（api-spec §7.7）：共用原因，逐条独立事务。 */
    @PostMapping("/api/reviews/batch-unpublish")
    @RequiresPermission("review:unpublish")
    public ApiResponse<BatchResult> batchUnpublish(@RequestBody(required = false) BatchUnpublishRequest request) {
        return ApiResponse.ok(batchReviewService.batchUnpublish(request));
    }
}
