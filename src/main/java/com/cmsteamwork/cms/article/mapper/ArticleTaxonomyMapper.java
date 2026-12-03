package com.cmsteamwork.cms.article.mapper;

import com.cmsteamwork.cms.article.query.CategoryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;

/**
 * 分类 / 标签的只读校验与 {@code article_tag} 关联写入（<b>临时适配</b>）。
 *
 * <p>表所有权：{@code category}、{@code tag}、{@code article_tag} 属于 F，C 只在保存文章时
 * 「读分类、读标签、写本文章的关联」。team-division §2.1 C 的原设计是调用 F 的
 * {@code TaxonomyService.replaceArticleTags}，但 F 的 {@code taxonomy/} 尚未合入，
 * 而文章保存不能因此缺一条路径。因此这里按「端口 + 适配」的同一思路，
 * 把三张表的 SQL 收在一个 C 自己的 Mapper 里，F 合入后改为委托他的 Service 即可
 * （调用点只有 {@code ArticleTaxonomyGateway} 一处）。
 *
 * <p>写操作只允许删/增<b>指定文章</b>的 {@code article_tag} 行，不触碰分类与标签本身。
 */
@Mapper
public interface ArticleTaxonomyMapper {

    /** 读分类（含已逻辑删除的行，便于区分「不存在」与「已删除」两种 400）。 */
    CategoryRow selectCategory(@Param("id") long id);

    /** 统计给定标签中真实存在且未删除的个数；与去重后数量比较即可发现无效 ID。 */
    int countExistingTags(@Param("ids") Collection<Long> ids);

    /** 清空某篇文章的标签关联（全量替换的前半步）。 */
    int deleteArticleTags(@Param("articleId") long articleId);

    /** 批量插入标签关联（全量替换的后半步）；空集合不调用。 */
    int insertArticleTags(@Param("articleId") long articleId, @Param("tagIds") Collection<Long> tagIds);
}
