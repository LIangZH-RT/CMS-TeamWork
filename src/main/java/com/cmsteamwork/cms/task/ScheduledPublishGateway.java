package com.cmsteamwork.cms.task;

import java.time.LocalDateTime;

/**
 * 到期自动发布的端口（E 定义，G 在 {@code article/flow} 里实现）。
 *
 * <p>E 的 {@link AutoPublishTask} 只负责“扫描哪些文章到期了”，<b>不直接写 article 表</b>：
 * 状态迁移必须走 G 的 {@code ArticleStateMachine}（INV-01），AUTO_PUBLISH 留痕必须走 H 的
 * {@code AuditWriter}（INV-04），这两件事都在 G 的实现里完成。E 通过本端口调用，保持域边界。
 *
 * <p>实现契约（G 实现时必须遵守）：
 * <ul>
 *   <li>方法标注 {@code @Transactional(propagation = REQUIRES_NEW)}：每篇一个独立事务，一篇失败不影响其他篇；</li>
 *   <li>内部按“当前状态 + #10 动作”走状态机，幂等：若文章已被撤回 / 改期 / 发布，返回 {@code false} 即可，不报错；</li>
 *   <li>{@code published_at} 与 AUTO_PUBLISH 留痕在同一事务内写入（architecture §6.1 / §6.4）。</li>
 * </ul>
 */
public interface ScheduledPublishGateway {

    /**
     * 尝试发布一篇已到期的待发布文章。
     *
     * @param articleId 文章 id
     * @param now       任务扫描时刻（UTC），用于判定到期与写入 published_at
     * @return 本次调用是否实际执行了发布（状态已变化而跳过时返回 false）
     */
    boolean publishDueArticle(long articleId, LocalDateTime now);
}
