package com.cmsteamwork.cms.article.review;

import com.cmsteamwork.cms.article.review.dto.BatchApproveItem;
import com.cmsteamwork.cms.article.review.dto.BatchApproveRequest;
import com.cmsteamwork.cms.common.dto.BatchItemResult;
import com.cmsteamwork.cms.common.dto.BatchResult;
import com.cmsteamwork.cms.article.review.dto.BatchUnpublishRequest;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 批量审核（<b>归属 D</b>：#40 批量审核通过、#41 批量下架；architecture.md §6.5、BR-BATCH-001～005）。
 *
 * <p>三条结构上的选择，答辩时要能讲清：
 * <ol>
 *   <li><b>外层不加 {@code @Transactional}</b>：一批不是一件事，一条失败不能回滚其他条（BR-BATCH-003）。
 *       外层若开事务，整批成功或整批失败，正好违反规则；</li>
 *   <li><b>每条用 {@link TransactionTemplate} 开 {@code REQUIRES_NEW}</b>，并在其中调用
 *       {@link ReviewActionService}（另一个 Bean）。这样既保证逐条独立提交 / 回滚，
 *       又避免「同类自调用绕过 Spring 代理、{@code @Transactional} 静默失效」的陷阱；</li>
 *   <li><b>批内失败变成结果行</b>：捕获 {@link ApiException} 转成该条的 {@code code / message}；
 *       不存在与无权对外的码都是 {@code 40400}、文案逐字相同（BR-BATCH-004、INV-09）。</li>
 * </ol>
 *
 * <p>整体校验（条目数、提交轮次缺失、共用原因）在<b>执行任何一条之前</b>完成，失败则整批不执行：
 * 条目去重后 1～50 条（{@code 400 40017}）；任一条缺 {@code submission_id} 整批 {@code 400 40010}；
 * 下架原因为空整批 {@code 400 40012}（api-spec §7.6、§7.7）。
 */
@Service
public class BatchReviewService {

    private static final Logger log = LoggerFactory.getLogger(BatchReviewService.class);

    /** BR-BATCH-002：去重后 1～50 条。 */
    private static final int MAX_BATCH_SIZE = 50;

    private final TransactionTemplate itemTransaction;
    private final ReviewActionService reviewActionService;

    public BatchReviewService(PlatformTransactionManager transactionManager,
                              ReviewActionService reviewActionService) {
        this.itemTransaction = new TransactionTemplate(transactionManager);
        // 每条一个独立事务：一条回滚不影响已成功的其他条（BR-BATCH-003）
        this.itemTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.reviewActionService = reviewActionService;
    }

    /**
     * #40 批量审核通过（FR-REVIEW-005、api-spec §7.6）。
     *
     * <p>每一条完整执行 #16 的规则：状态闸、提交轮次、立即发布或进入待发布、留痕。
     * 轮次保护不因批量而放宽（BR-BATCH-005）。
     */
    public BatchResult batchApprove(BatchApproveRequest request) {
        List<BatchApproveItem> items = normalizeApproveItems(request);
        List<BatchItemResult> results = new ArrayList<>(items.size());
        for (BatchApproveItem item : items) {
            results.add(executeOne(item.articleId(),
                    () -> reviewActionService.approve(item.articleId(), item.submissionId())));
        }
        return BatchResult.of(results);
    }

    /**
     * #41 批量下架（FR-REVIEW-006、api-spec §7.7）。
     *
     * <p>本批共用一个下架原因；每一条完整执行 #18 的规则（状态闸、留痕、审核标准版本）。
     */
    public BatchResult batchUnpublish(BatchUnpublishRequest request) {
        List<Long> articleIds = normalizeArticleIds(request == null ? null : request.articleIds());
        String reason = ReviewInput.requireReason(request == null ? null : request.reason(), "reason");

        List<BatchItemResult> results = new ArrayList<>(articleIds.size());
        for (Long articleId : articleIds) {
            results.add(executeOne(articleId,
                    () -> reviewActionService.unpublish(articleId, reason)));
        }
        return BatchResult.of(results);
    }

    /**
     * 在独立事务里执行一条，并把异常转成结果行。
     *
     * <p>{@code action} 由调用方传入，实际执行的是 {@link ReviewActionService} 的方法——
     * 另一个 Bean，所以 {@code @Transactional} 走代理，不会因自调用失效。
     */
    private BatchItemResult executeOne(long articleId, Runnable action) {
        try {
            itemTransaction.executeWithoutResult(status -> action.run());
            return BatchItemResult.ok(articleId);
        } catch (ApiException ex) {
            ErrorCode code = ex.getErrorCode();
            return BatchItemResult.failed(articleId, code.code(), code.message());
        } catch (RuntimeException ex) {
            // 单条意外失败不影响其他条；对外只给统一 50000，不回显 SQL / 堆栈
            log.error("批量审核单条失败：articleId={}", articleId, ex);
            return BatchItemResult.failed(articleId,
                    ErrorCode.INTERNAL_ERROR.code(), ErrorCode.INTERNAL_ERROR.message());
        }
    }

    /** 去重（按 article_id，保留首次出现）并校验条目数与提交轮次（api-spec §4.18）。 */
    private List<BatchApproveItem> normalizeApproveItems(BatchApproveRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(ErrorCode.BATCH_SIZE_INVALID);
        }
        List<BatchApproveItem> items = new ArrayList<>();
        for (BatchApproveItem item : request.items()) {
            if (item == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
            ReviewInput.requireSubmissionId(item.submissionId());
            items.add(item);
        }
        return dedupeAndLimit(items, BatchApproveItem::articleId);
    }

    /** 去重并校验条目数；空 / 超过 50 条整批拒绝，不执行任何一条（BR-BATCH-002）。 */
    private List<Long> normalizeArticleIds(List<Long> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) {
            throw new ApiException(ErrorCode.BATCH_SIZE_INVALID);
        }
        return dedupeAndLimit(rawIds, Function.identity());
    }

    /**
     * 批量条目的公共骨架：逐条校验 ID 为长整数、按 ID 去重（保留首次出现）、去重后 1～50 条。
     *
     * <p>{@code 40017} 只在这里抛，单条接口与批量的数量口径因此始终一致（BR-BATCH-002）。
     */
    private static <T> List<T> dedupeAndLimit(List<T> items, Function<T, Long> idOf) {
        Map<Long, T> distinct = new LinkedHashMap<>();
        for (T item : items) {
            long articleId = ReviewInput.requireArticleId(idOf.apply(item));
            distinct.putIfAbsent(articleId, item);
        }
        if (distinct.isEmpty() || distinct.size() > MAX_BATCH_SIZE) {
            throw new ApiException(ErrorCode.BATCH_SIZE_INVALID);
        }
        return new ArrayList<>(distinct.values());
    }
}
