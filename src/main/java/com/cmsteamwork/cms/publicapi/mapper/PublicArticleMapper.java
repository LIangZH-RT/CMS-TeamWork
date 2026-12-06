package com.cmsteamwork.cms.publicapi.mapper;

import com.cmsteamwork.cms.publicapi.PublicArticleQuery;
import com.cmsteamwork.cms.publicapi.dto.PublicArticleRow;
import com.cmsteamwork.cms.publicapi.dto.PublicCategoryRow;
import com.cmsteamwork.cms.publicapi.dto.PublicTagRow;
import com.cmsteamwork.cms.publicapi.dto.TagRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 公开读模型（{@code publicapi} 包，<b>只有 SELECT</b>；不被任何后台包依赖，arch §3.1）。
 *
 * <p><b>不在 SQL 里写 {@code status} 条件</b>：可见性由 F 的 {@code ArticleScopeBinder} 设置
 * {@code PUBLIC} scope、再由 {@code ArticleOwnershipInterceptor} 追加 {@code status = 'PUBLISHED'}
 * （arch §5.5、INV-10）。这里若自己再写一遍，就变成「两个地方各保证一次」——漏改一处不报错，
 * 而这正是 INV-10 要消灭的形态。
 *
 * <p>拦截器只改写<b>顶层</b>与 JOIN 里的 {@code article} 表，子查询不追加（BR-TAX-004 的引用检查需要看全部文章）。
 * 因此这里的标签交集子查询与媒体引用子查询只读 {@code article_tag} / {@code media_file}，
 * 不自己去 {@code article} 表复查状态——它们天然被外层那一行的可见性约束着。
 *
 * <p><b>表所有者：</b>本 XML 只读 {@code article}（C）、{@code category}/{@code tag}/{@code article_tag}（F）、
 * {@code media_file}（E）。写这条 SQL 的人不是表所有者，只做只读联表，
 * 按 {@code module-boundaries.md} §3 第 3 条在 PR 里 @ 各所有者。
 */
@Mapper
public interface PublicArticleMapper {

    /**
     * 当页文章列表：主表列 + 分类名 + 封面/音频 media_id 是否存在。
     *
     * <p>{@code orderBy} 由 {@link PublicArticleQuery} 解析出方向后传入的<b>常量列名</b>
     * （{@code a.published_at}），不含任何用户输入，因此 XML 里的 {@code ${}} 无注入面。
     */
    List<PublicArticleRow> selectPage(@Param("q") PublicArticleQuery query,
                                      @Param("orderColumn") String orderColumn,
                                      @Param("orderDirection") String orderDirection);

    /** 与 {@link #selectPage} 同条件的总数（X-ISO-03：先过滤再计数，不得先全量计数）。 */
    long count(@Param("q") PublicArticleQuery query);

    /** 单篇文章的主表列 + 分类名 + 封面/音频 media_id；查不到返回 {@code null}。 */
    PublicArticleRow selectPublicArticle(@Param("id") long id);

    /** 一批文章的标签（按 {@code tag.id} 升序），供列表避免 N+1。 */
    List<TagRow> selectTagsOfArticles(@Param("ids") Collection<Long> articleIds);

    /** 某篇文章的标签（按 {@code tag.id} 升序）。 */
    List<TagRow> selectTagsOf(@Param("articleId") long articleId);

    /**
     * 导航聚合：被<b>已发布</b>文章引用的启用分类，带父分类信息用于整枝判定。
     *
     * <p>这里出现 {@code article} 表，所以会被拦截器追加 {@code status = 'PUBLISHED'}——
     * 这就是「下架后立即不再计入」的实现，不额外写条件，也不缓存。
     */
    List<PublicCategoryRow> selectReferencedCategories();

    /** 导航聚合：被<b>已发布</b>文章引用的标签，按 {@code id} 升序。 */
    List<PublicTagRow> selectReferencedTags();
}
