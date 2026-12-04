package com.cmsteamwork.cms.article.mapper;

import com.cmsteamwork.cms.article.query.ArticleSubmissionRow;
import com.cmsteamwork.cms.article.query.ArticleTrailRow;
import com.cmsteamwork.cms.security.ArticleScopeExempt;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 留痕只读查询（<b>表所有者 H</b>，C 只读；SRS §7.2（3）、api-spec §4.10 / §4.11）。
 *
 * <p>{@code audit_log} 的<b>写</b>入口只有 H 的 {@code AuditWriter}，本 Mapper 只有 SELECT，
 * 不提供任何 update / delete（INV-04）。C 需要的是三样派生信息：
 * <ul>
 *   <li>列表：跨类型（驳回 / 下架）取最新一条 → {@code latest_event}；</li>
 *   <li>详情：按类型分别取最新一条 → {@code latest_rejection} / {@code latest_unpublish}；</li>
 *   <li>{@code submitted_at} 与 {@code current_submission_id}：最近一次「提交审核」留痕的
 *       时间与 ID（提交轮次不建表，轮次 ID 就是那条留痕的 ID，team-division §1.2）。</li>
 * </ul>
 * H 的 {@code LatestTrailQuery} 合入后本 Mapper 可整体替换，调用方不变。
 */
@Mapper
public interface ArticleTrailMapper {

    /** 一批文章的「最近一次驳回或下架」：窗口函数按操作时间跨类型取最新一条。
     *  豁免归属闸：FROM 是子查询派生表，子查询里只查 audit_log（不查 article 表），
     *  文本 mentionsArticle 误匹配 article_id 列名；article_ids 由调用方传入，安全边界在 Service 层。 */
    @ArticleScopeExempt
    List<ArticleTrailRow> selectLatestEvents(@Param("ids") Collection<Long> ids);

    /** 一批文章最近一次「提交审核」留痕（时间 + ID）。同上豁免理由。 */
    @ArticleScopeExempt
    List<ArticleSubmissionRow> selectLatestSubmissions(@Param("ids") Collection<Long> ids);

    /** 单篇文章某类事件的最新一条（详情用；{@code action} 取 {@code REJECT} / {@code UNPUBLISH}）。 */
    ArticleTrailRow selectLatestByAction(@Param("articleId") long articleId, @Param("action") String action);

    /** 是否存在任何留痕：删除草稿前判断「是否曾经提交过」（BR-DEL-001、40903）。 */
    int countByArticle(@Param("articleId") long articleId);
}
