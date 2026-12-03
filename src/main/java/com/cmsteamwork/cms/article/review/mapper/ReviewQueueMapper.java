package com.cmsteamwork.cms.article.review.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cmsteamwork.cms.article.review.query.ReviewQueueRow;
import com.cmsteamwork.cms.article.review.query.ReviewTagRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 审核队列查询 Mapper（<b>归属 D</b>）。
 *
 * <p>只读联表写在本模块的 XML 里（team-division.md §3.5 第 1 条）：
 * {@code article} 归 C、{@code user} 归 B、{@code category} / {@code tag} / {@code article_tag} 归 F、
 * {@code audit_log} 归 H，这里<b>只有 SELECT</b>，不写任何别人的表结构、也不写别人的表。
 *
 * <p>两条查询构成一页的完整数据，避免 N+1：一条分页联表查文章 + 作者 + 分类 + 提交轮次，
 * 一条按本页文章 ID 批量查标签。手写 SQL 必须自己带 {@code deleted = 0}（AGENTS.md §4、INV-12）。
 */
@Mapper
public interface ReviewQueueMapper {

    /**
     * 待审核队列：固定按提交时间升序、同一时间按文章 ID 升序（先提交先审，api-spec §7.1）。
     *
     * <p>分页由 MyBatis-Plus 的 {@code PaginationInnerInterceptor} 处理，
     * {@code total} 基于同一套筛选条件计算（api-spec §1.5）。
     *
     * @param pendingReviewStatus 待审核状态代码，由 Service 从枚举取（XML 不硬编码）
     * @param submitAction        提交审核留痕的动作代码，由 Service 从枚举取
     * @param tagIds              多标签取交集；为空表示不筛选
     * @param tagCount            交集标签个数，与 {@code tagIds} 一起使用
     */
    IPage<ReviewQueueRow> selectQueue(IPage<ReviewQueueRow> page,
                                      @Param("pendingReviewStatus") String pendingReviewStatus,
                                      @Param("submitAction") String submitAction,
                                      @Param("categoryId") Long categoryId,
                                      @Param("tagIds") List<Long> tagIds,
                                      @Param("tagCount") int tagCount,
                                      @Param("authorId") Long authorId,
                                      @Param("keywordLike") String keywordLike);

    /** 本页文章引用的标签；一次查完，不逐条文章查（N+1 落点）。 */
    List<ReviewTagRow> selectTagsByArticleIds(@Param("articleIds") List<Long> articleIds);
}
