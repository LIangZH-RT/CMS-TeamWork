package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.entity.ArticleEntity;
import com.cmsteamwork.cms.article.mapper.ArticleMapper;
import com.cmsteamwork.cms.article.query.ArticleRow;
import com.cmsteamwork.cms.common.enums.ArticleStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 文章写路径（<b>表所有者 C</b>，arch §5.3 第三层）。
 *
 * <p>约束（评审按此逐条看）：
 * <ol>
 *   <li><b>只有本类持有 {@code ArticleMapper} 的写方法</b>：Service 与其它包都不直接写 article；</li>
 *   <li>每条语句都在 SQL 里带归属 / 前状态条件，影响行数不是 1 由调用方映射为 404 / 409，
 *       不做「先查后写」那种有竞态的实现；</li>
 *   <li>{@link #transitionStatus} 是 {@code status} 列的唯一写入口（INV-01、X-STATE-01），
 *       供 G 的状态机调用。本方法<b>不校验</b>迁移路径是否合法——那是状态机的职责，
 *       这里只保证「前状态没被并发改掉」（{@code WHERE status = from}）。</li>
 * </ol>
 *
 * <p>{@code article_tag} 的写入不在这里：它是 F 的表，由 {@link ArticleTaxonomyGateway} 统一处理。
 */
@Component
public class ArticleRepository {

    private final ArticleMapper articleMapper;

    public ArticleRepository(ArticleMapper articleMapper) {
        this.articleMapper = articleMapper;
    }

    /** 新建草稿，返回自增 ID。状态由调用方固定写 {@code DRAFT}，不接受外部传入。 */
    public long insertDraft(ArticleEntity article) {
        articleMapper.insert(article);
        return article.getId();
    }

    /**
     * 内容全量保存（版本号 +1）。
     *
     * @return 影响行数；0 表示版本冲突或状态已不可编辑，由调用方复核后决定 409 的具体子码
     */
    public int updateContent(ArticleEntity article, int expectedVersion) {
        return articleMapper.updateContent(article, expectedVersion);
    }

    /**
     * 审核流用的行锁读取（{@code SELECT ... FOR UPDATE}），<b>必须在事务内调用</b>。
     *
     * <p>给 #21 的审核流拿「锁内快照」：锁住 article 行之后再判定提交轮次与状态，
     * 最后迁移并写留痕。没有这一步，「轮次判定」与「状态迁移」之间会有竞态窗口，
     * 两名管理员可能各自通过轮次检查（SRS §5.6）。
     *
     * @return 未删除的文章行；{@code null} 表示不存在或已逻辑删除
     */
    public ArticleRow selectForUpdate(long articleId) {
        return articleMapper.selectForUpdate(articleId);
    }

    /**
     * 逻辑删除草稿，并在同一条语句里清空两个媒体引用列
     * （先置空再删 {@code media_file} 行，否则撞 V11 外键，schema §9 第 3 条）。
     *
     * @return 影响行数；0 = 不属于当前用户 / 已删除 / 状态不是草稿
     */
    public int softDeleteDraft(long articleId, long authorId) {
        return articleMapper.softDeleteDraft(articleId, authorId);
    }

    /**
     * 状态迁移（G 的状态机调用）。
     *
     * @param scheduledPublishTime 新预定时间；{@code clearScheduled=true} 时必须为 {@code null}（两者互斥）
     * @param clearScheduled       {@code true} 表示把预定发布时间置空（撤回），与「保持原值」区分开
     * @return 影响行数；0 表示前状态已被并发改变 → 调用方返回 409 STATE_CONFLICT
     */
    public int transitionStatus(long articleId, ArticleStatus from, ArticleStatus to,
                                LocalDateTime scheduledPublishTime, boolean clearScheduled,
                                LocalDateTime publishedAt) {
        return articleMapper.transition(articleId, from.code(), to.code(),
                scheduledPublishTime, clearScheduled, publishedAt);
    }
}
