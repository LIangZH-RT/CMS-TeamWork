package com.cmsteamwork.cms.article.flow.mapper;

import com.cmsteamwork.cms.article.flow.ArticleReviewRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 文章状态迁移的 SQL 收口（{@code article} 表，<b>所有者 C</b>；状态列由 G 的状态机写）。
 *
 * <p>只有两条语句：读（行锁）与条件 UPDATE。条件 UPDATE 的 {@code WHERE status = #{fromStatus}}
 * 就是状态闸本身——并发下状态已被别人改走时影响行数为 0，调用方据此返回 409（SRS §5.6），
 * 而不是把新状态覆盖上去。
 *
 * <p>本接口<b>只被</b> {@link com.cmsteamwork.cms.article.flow.ArticleStateMachine} 使用；
 * 状态写入没有第二个入口（INV-01）。
 */
@Mapper
public interface ArticleTransitionMapper {

    /**
     * 在事务内锁定文章行（{@code SELECT ... FOR UPDATE}），供审核流做状态与轮次判定。
     *
     * <p>逻辑删除的文章视为不存在（{@code deleted = 0}，INV-12）。
     */
    @Select("""
            SELECT id, status, scheduled_publish_time, published_at
              FROM article
             WHERE id = #{id}
               AND deleted = 0
             FOR UPDATE
            """)
    ArticleReviewRow lockById(@Param("id") long id);

    /**
     * 条件状态迁移。
     *
     * <p>{@code published_at} 用 {@code COALESCE}：传 {@code null} 表示本次迁移不改实际发布时间
     * （待审核 → 待发布），传时间表示写入本次实际发布时间（待审核 → 已发布）。
     *
     * @return 影响行数；1 表示迁移成功，0 表示状态已被并发改变
     */
    @Update("""
            UPDATE article
               SET status = #{toStatus},
                   published_at = COALESCE(#{publishedAt,jdbcType=TIMESTAMP}, published_at)
             WHERE id = #{id}
               AND status = #{fromStatus}
               AND deleted = 0
            """)
    int transition(@Param("id") long id,
                   @Param("fromStatus") String fromStatus,
                   @Param("toStatus") String toStatus,
                   @Param("publishedAt") LocalDateTime publishedAt);
}
