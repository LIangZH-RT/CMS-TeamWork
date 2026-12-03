package com.cmsteamwork.cms.article.mapper;

import com.cmsteamwork.cms.article.ArticleFilter;
import com.cmsteamwork.cms.article.query.ArticleMediaRow;
import com.cmsteamwork.cms.article.query.ArticleRow;
import com.cmsteamwork.cms.article.query.ArticleTagRow;
import com.cmsteamwork.cms.article.query.StatusCountRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 文章读查询（<b>归属 C</b>，XML 实现；api-spec §6.1～§6.3）。
 *
 * <p>为什么手写 SQL 而不是 MP 的 {@code LambdaQueryWrapper}：
 * <ul>
 *   <li>标签筛选是<b>交集</b>语义（BR-SEARCH-005），需要 {@code COUNT(DISTINCT tag_id) = n}；</li>
 *   <li>按一级分类筛选要包含子分类（BR-SEARCH-008），需要子查询；</li>
 *   <li>列表要带 {@code EXISTS(audit_log)} 与联表投影，避免逐行补查（N+1）。</li>
 * </ul>
 * 归属条件统一由 {@code scopeAuthorId} 传进来（{@code null} = 管理员全部），
 * 列表 / 计数 / 详情三处使用<b>同一个</b> {@code <sql id="scope">} 片段，
 * 避免「某一处漏写归属」这种评审看不出来的漏洞（BR-ISO-003、X-ISO-02）。
 */
@Mapper
public interface ArticleQueryMapper {

    /** 分页查询；{@code orderBy} 由 {@link ArticleFilter} 按白名单生成，不含用户输入。 */
    List<ArticleRow> selectPage(@Param("f") ArticleFilter filter,
                                @Param("scopeAuthorId") Long scopeAuthorId,
                                @Param("offset") long offset,
                                @Param("limit") int limit);

    /** 同条件的总数（X-ISO-03：先过滤再计数，不得先全量计数）。 */
    long count(@Param("f") ArticleFilter filter, @Param("scopeAuthorId") Long scopeAuthorId);

    /** 详情：不存在 / 已逻辑删除 / 不在可见范围内都返回 {@code null}，由调用方统一转 404。 */
    ArticleRow selectDetail(@Param("id") long id, @Param("scopeAuthorId") Long scopeAuthorId);

    /** 批量装载标签（列表 / 详情避免 N+1）。 */
    List<ArticleTagRow> selectTags(@Param("ids") Collection<Long> ids);

    /** 批量装载媒体行（封面 / 音频 / 正文图片的 MIME 与大小）。 */
    List<ArticleMediaRow> selectMedia(@Param("ids") Collection<Long> ids);

    /** 按状态分组计数（#32 复用同一套过滤条件），不含已逻辑删除的文章。 */
    List<StatusCountRow> countByStatus(@Param("f") ArticleFilter filter, @Param("scopeAuthorId") Long scopeAuthorId);
}
