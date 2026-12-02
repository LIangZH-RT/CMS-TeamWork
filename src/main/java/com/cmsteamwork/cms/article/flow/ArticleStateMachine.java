package com.cmsteamwork.cms.article.flow;

import com.cmsteamwork.cms.article.flow.mapper.ArticleTransitionMapper;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.ArticleStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 文章状态机（<b>归属 G</b>，architecture.md §5.3、INV-01）。
 *
 * <p><b>为什么这个文件现在就存在：</b>G 的状态机属于 M2/M3，尚未合入；D 的审核流要在
 * 「状态、实际发布时间、留痕共同成功」的前提下落地（SRS §5.6），不能自己再写一条
 * {@code UPDATE article SET status}。因此这里先按 arch §5.3 的形态落一个<b>最小实现</b>，
 * 只覆盖管理员触发的 4 条迁移（§5.2 #6～#9）：
 * <ul>
 *   <li>待审核 → 驳回（#6）</li>
 *   <li>待审核 → 已发布（#7，立即发布，同时写 {@code published_at}）</li>
 *   <li>待审核 → 待发布（#8）</li>
 *   <li>已发布 → 已下架（#9）</li>
 * </ul>
 * G 的完整状态机（11 条迁移、{@code allowedActions}、C 的 {@code ArticleRepository.transition*}
 * 对接）合入后，<b>以 G 的版本为准</b>，审核流只改调用名，不再持有状态写入 SQL。
 *
 * <p>不变量的保持方式：全代码库对 {@code article.status} 的写入只有
 * {@link ArticleTransitionMapper#transition} 这一条语句，而它只被本类调用。
 * 因此「进入已发布的唯一路径是审核通过」仍然是一条结构事实（INV-01）。
 *
 * <p>本类<b>不判断权限、不判断归属</b>：权限在切面（404），归属在 scope（404），
 * 状态闸才是 409（SRS §4.4）。行锁由调用方的事务提供，本类不自己开事务。
 */
@Component
public class ArticleStateMachine {

    private final ArticleTransitionMapper articleTransitionMapper;

    public ArticleStateMachine(ArticleTransitionMapper articleTransitionMapper) {
        this.articleTransitionMapper = articleTransitionMapper;
    }

    /**
     * 锁定文章并返回审核所需的四列快照。
     *
     * @return 文章不存在或已逻辑删除时为 {@code null}（调用方映射为 404）
     */
    public ArticleReviewRow lockForReview(long articleId) {
        return articleTransitionMapper.lockById(articleId);
    }

    /** 迁移 #7：待审核 → 已发布，并写入本次实际发布时间（BR-PUB-003、BR-PUB-005）。 */
    public void approveToPublished(long articleId, LocalDateTime publishedAt) {
        if (publishedAt == null) {
            throw new IllegalArgumentException("立即发布必须写入实际发布时间（SRS §5.5）");
        }
        transact(articleId, ArticleStatus.PENDING_REVIEW, ArticleStatus.PUBLISHED, publishedAt);
    }

    /** 迁移 #8：待审核 → 待发布，不改实际发布时间（BR-PUB-004）。 */
    public void approveToScheduled(long articleId) {
        transact(articleId, ArticleStatus.PENDING_REVIEW, ArticleStatus.SCHEDULED, null);
    }

    /** 迁移 #6：待审核 → 驳回，必须已由调用方校验驳回类别与意见（BR-004）。 */
    public void reject(long articleId) {
        transact(articleId, ArticleStatus.PENDING_REVIEW, ArticleStatus.REJECTED, null);
    }

    /** 迁移 #9：已发布 → 已下架，保留上次 {@code published_at}（SRS §5.5）。 */
    public void unpublish(long articleId) {
        transact(articleId, ArticleStatus.PUBLISHED, ArticleStatus.UNPUBLISHED, null);
    }

    /**
     * 条件 UPDATE 的唯一执行点。影响行数不是 1 说明状态已被并发改变，
     * 按 SRS §5.6 返回 409（此时请求者本来就看得到这篇文章，409 不泄露新信息）。
     */
    private void transact(long articleId, ArticleStatus from, ArticleStatus to, LocalDateTime publishedAt) {
        int affected = articleTransitionMapper.transition(
                articleId, from.code(), to.code(), publishedAt);
        if (affected != 1) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
    }
}
