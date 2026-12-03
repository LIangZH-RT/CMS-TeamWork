package com.cmsteamwork.cms.article.flow.mapper;

import com.cmsteamwork.cms.article.flow.ArticleReviewRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审核流唯一需要的只读 SQL：行锁读取（{@code article} 表，<b>所有者 C</b>；读取方法归 G）。
 *
 * <p>为什么不是 {@code ArticleMapper#selectForUpdate}：那条语句返回整行
 * {@code ArticleRow}（含正文），而审核流只该看到四列（INV-03、BR-007）。
 * 把「审核能读什么」收在这条 SQL 里，比在 Service 里「查全行但不用」更难写错。
 *
 * <p>{@code FOR UPDATE} 必须在事务内才有意义——调用方是审核 Service 的
 * {@code @Transactional} 方法（SRS §5.6）。
 *
 * <p><b>TEAM-ACK</b>：本接口由 D 在 #21 补上，待 G / C 认领（见 {@code ReviewArticleGatewayAdapter}）。
 */
@Mapper
public interface ArticleLockMapper {

    /**
     * 锁定文章行并返回审核所需的四列。
     *
     * <p>逻辑删除的文章视为不存在（{@code deleted = 0}，INV-12）。
     *
     * @return 文章不存在或已逻辑删除时为 {@code null}
     */
    @Select("""
            SELECT id, status, scheduled_publish_time, published_at
              FROM article
             WHERE id = #{id}
               AND deleted = 0
             FOR UPDATE
            """)
    ArticleReviewRow lockById(@Param("id") long id);
}
