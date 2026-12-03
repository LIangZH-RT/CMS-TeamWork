package com.cmsteamwork.cms.article.flow;

import com.cmsteamwork.cms.article.ArticleRepository;
import com.cmsteamwork.cms.article.flow.mapper.ArticleLockMapper;
import com.cmsteamwork.cms.article.review.port.ReviewArticleGateway;
import com.cmsteamwork.cms.article.review.port.ReviewArticleSnapshot;
import com.cmsteamwork.cms.common.enums.ArticleStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * {@code ReviewArticleGateway} 的适配（<b>端口由 D 声明，本实现归属 G + C</b>）。
 *
 * <p>形状按 team-division.md §3.5 第 11 条的「端口 + 适配」：审核流在
 * {@code article/review/port/} 只声明它需要什么，这里的实现把端口方法落到
 * C 的 {@link ArticleRepository}（{@code status} 列的唯一写入口，INV-01）与行锁上。
 *
 * <p>为什么需要在 {@code article/flow/} 而不是让审核流直接调 {@code ArticleRepository}：
 * <ul>
 *   <li>审核流不该知道「迁移前状态」这类状态机知识——那是 G 的职责（arch §5.3）；</li>
 *   <li>端口方法名就是四条迁移路径的名字，#7 / #8 / #6 / #9，一一对应 SRS §5.2；</li>
 *   <li>依赖方向是「G + C → D」：审核流只 import {@code port/}，不让 D 的包被 G 反向依赖。</li>
 * </ul>
 *
 * <p>三条必须保持的性质：
 * <ol>
 *   <li><b>不自己开事务</b>：调用方（审核 Service）用 {@code @Transactional} 把行锁、迁移与留痕包在一起（SRS §5.6）；</li>
 *   <li><b>条件 UPDATE 以前状态为 WHERE</b>：并发下状态已被改走时返回 {@code false}，
 *       由审核流映射 409，而不是把新状态覆盖上去；</li>
 *   <li><b>迁移路径不能凭空出现</b>：本类只暴露 SRS §5.2 里管理员可触发的四条，
 *       其余 7 条（提交 / 撤回 / 改期 / 到期发布）不在这里，因此审核流无法借道越权。</li>
 * </ol>
 *
 * <p><b>TEAM-ACK</b>：本类由 D 在 #21 补上（否则 {@code ReviewActionService} 无法装配）。
 * 请 G / C 在 PR #21 上 ack 认领；未 ack 前归属仍是 G（状态机）+ C（{@code ArticleRepository}）。
 * G 的完整状态机合入后，本类应并入 {@code ArticleStateMachine} 并删除。
 */
@Component
public class ReviewArticleGatewayAdapter implements ReviewArticleGateway {

    private final ArticleRepository articleRepository;
    private final ArticleLockMapper articleLockMapper;

    public ReviewArticleGatewayAdapter(ArticleRepository articleRepository,
                                       ArticleLockMapper articleLockMapper) {
        this.articleRepository = articleRepository;
        this.articleLockMapper = articleLockMapper;
    }

    @Override
    public ReviewArticleSnapshot lock(long articleId) {
        ArticleReviewRow row = articleLockMapper.lockById(articleId);
        if (row == null) {
            return null;
        }
        return new ReviewArticleSnapshot(row.getId(), row.getStatus().code(),
                row.getScheduledPublishTime(), row.getPublishedAt());
    }

    @Override
    public boolean transitionToPublished(long articleId, LocalDateTime publishedAt) {
        return transition(articleId, ArticleStatus.PENDING_REVIEW, ArticleStatus.PUBLISHED,
                null, false, publishedAt) == 1;
    }

    @Override
    public boolean transitionToScheduled(long articleId) {
        return transition(articleId, ArticleStatus.PENDING_REVIEW, ArticleStatus.SCHEDULED,
                null, false, null) == 1;
    }

    @Override
    public boolean transitionToRejected(long articleId) {
        return transition(articleId, ArticleStatus.PENDING_REVIEW, ArticleStatus.REJECTED,
                null, false, null) == 1;
    }

    @Override
    public boolean transitionToUnpublished(long articleId) {
        // 下架保留上次 published_at（SRS §5.5）：这里的 publishedAt 传 null，C 的 SQL 不会改它
        return transition(articleId, ArticleStatus.PUBLISHED, ArticleStatus.UNPUBLISHED,
                null, false, null) == 1;
    }

    private int transition(long articleId, ArticleStatus from, ArticleStatus to,
                           LocalDateTime scheduledPublishTime, boolean clearScheduled,
                           LocalDateTime publishedAt) {
        return articleRepository.transitionStatus(articleId, from, to,
                scheduledPublishTime, clearScheduled, publishedAt);
    }
}
