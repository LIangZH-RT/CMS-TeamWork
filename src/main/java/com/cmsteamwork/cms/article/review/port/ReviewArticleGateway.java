package com.cmsteamwork.cms.article.review.port;

import java.time.LocalDateTime;

/**
 * 审核流对文章状态迁移的端口（<b>由 D 声明，归属 G + C 实现</b>）。
 *
 * <p>按 team-division.md §3.5 第 11 条的「端口 + 适配」：审核流需要用到的形状写在
 * 自己的包里，由状态机 / 写路径的所有者实现或适配，依赖方向是「所有者 → D」，
 * 不是 D 去 {@code article/flow} 写替身。{@code article.status} 只有一个写入口
 * （{@code ArticleStateMachine.transition}，INV-01），这里的方法名只是它的四张脸。
 *
 * <p>实现约定（供 G 适配时对照）：
 * <ul>
 *   <li>必须在调用方的事务内执行，条件 UPDATE 以「原状态」为 WHERE 条件；</li>
 *   <li>状态已被并发改走时不抛异常，返回 {@code false}，由审核流映射为 {@code 409 40900}；</li>
 *   <li>锁定语义：{@link #lock} 之内到迁移之间，同一篇文章的行不应被其他事务改动
 *       （SRS §5.6 的轮次与状态判定都在锁内完成）。</li>
 * </ul>
 */
public interface ReviewArticleGateway {

    /**
     * 在事务内锁定文章行并返回审核所需快照（对应状态机的 {@code SELECT … FOR UPDATE}）。
     *
     * @return 文章不存在或已逻辑删除时为 {@code null}（调用方映射为 404）
     */
    ReviewArticleSnapshot lock(long articleId);

    /**
     * 迁移 #7：待审核 → 已发布，并写入本次实际发布时间（BR-PUB-003、BR-PUB-005）。
     *
     * @return {@code true} 迁移成功；{@code false} 当前状态已不是待审核
     */
    boolean transitionToPublished(long articleId, LocalDateTime publishedAt);

    /** 迁移 #8：待审核 → 待发布，不改实际发布时间（BR-PUB-004）。 */
    boolean transitionToScheduled(long articleId);

    /** 迁移 #6：待审核 → 驳回（BR-004；类别与意见已由调用方校验）。 */
    boolean transitionToRejected(long articleId);

    /** 迁移 #9：已发布 → 已下架，保留上次 {@code published_at}（SRS §5.5）。 */
    boolean transitionToUnpublished(long articleId);
}
