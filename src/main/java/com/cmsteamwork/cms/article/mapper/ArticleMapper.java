package com.cmsteamwork.cms.article.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.article.entity.ArticleEntity;
import com.cmsteamwork.cms.article.query.ArticleRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * {@code article} 表的写 Mapper（<b>表所有者 C</b>，迁移 V5 / V11）。
 *
 * <p>架构约定（arch §5.3 第三层）：<b>对 article 的写操作只能经这里的三条语句</b>，
 * 每条都在 SQL 里显式带归属或前状态条件，影响行数不是 1 由调用方映射为 404 / 409。
 * 这样管理员作用域（ALL）也不会顺带获得内容写权限——写路径根本不看 scope（BR-007）。
 *
 * <p>状态列的写入只有 {@link #transition} 一条语句，且只被
 * {@code ArticleRepository#transitionStatus} 调用（INV-01、X-STATE-01）。
 */
@Mapper
public interface ArticleMapper extends BaseMapper<ArticleEntity> {

    /**
     * 保存内容字段（全量替换）并做乐观锁：{@code version} 相等才更新，成功后 {@code version + 1}。
     *
     * <p>WHERE 里同时限定 {@code author_id} 与允许编辑的三个状态：前者是归属闸（404），
     * 后者是状态闸（409，由调用方在影响行数为 0 时复核状态区分）。
     *
     * @return 影响行数；0 = 版本或状态已被并发改变
     */
    int updateContent(@Param("a") ArticleEntity article, @Param("expectedVersion") int expectedVersion);

    /**
     * 逻辑删除草稿：{@code deleted = id}，且只允许 {@code DRAFT} 且从未提交过（留痕由调用方先行校验）。
     *
     * <p>只删文章行不改媒体列：调用方必须先清空 {@code cover_media_id} / {@code audio_media_id}
     * 再删 media_file 行，否则会撞 V11 的两个外键（schema §9 第 3 条）。
     */
    int softDeleteDraft(@Param("id") long id, @Param("authorId") long authorId);

    /**
     * 状态迁移的唯一语句（供 G 的状态机调用，SRS §5.2 的 11 条路径）。
     *
     * <p>{@code WHERE status = from} 是状态闸的并发保护：两名管理员同时审核同一篇时，
     * 只有先拿到锁/先执行的一方命中，另一方影响行数为 0 → 409（SRS §5.6）。
     * {@code updated_at} 刻意不动：它的语义是「内容最后修改时间」，状态迁移不是内容修改。
     *
     * @param scheduledPublishTime 新预定时间，可为 {@code null}（配合 {@code clearScheduled} 区分「不改」与「置空」）
     * @param clearScheduled       {@code true} 表示把预定时间置空（撤回）
     * @param publishedAt          本次实际发布时间，{@code null} 表示不修改
     */
    int transition(@Param("id") long id,
                   @Param("from") String from,
                   @Param("to") String to,
                   @Param("scheduledPublishTime") LocalDateTime scheduledPublishTime,
                   @Param("clearScheduled") boolean clearScheduled,
                   @Param("publishedAt") LocalDateTime publishedAt);

    /**
     * 行锁读取（{@code SELECT ... FOR UPDATE}），供审核流使用：<b>必须在事务内调用</b>。
     *
     * <p>审核的硬要求是「轮次匹配、状态判定、审核结果与留痕写入共同成功」（SRS §5.6）。
     * 只靠 {@link #transition} 的 {@code WHERE status = from} 无法防住「两名管理员同时审核、
     * 轮次检查都在锁外通过」——这里先把 article 行锁住，拿到锁内快照再判定，
     * 并发的审核 / 提交 / 编辑会被阻塞到本事务结束。
     *
     * <p>只锁 article 行；audit_log 的轮次查询由 H 在同一事务内完成。
     *
     * @return 未删除的文章行；{@code null} 表示 id 不存在或已逻辑删除
     */
    ArticleRow selectForUpdate(@Param("id") long id);
}
