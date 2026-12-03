package com.cmsteamwork.cms.taxonomy.mapper;

import com.cmsteamwork.cms.security.ArticleScopeExempt;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 分类 / 标签的「是否被文章引用」查询（<b>表所有者 F</b>，读 {@code article} / {@code article_tag}）。
 *
 * <p><b>这几个方法必须绕过归属 scope，且已用 {@link ArticleScopeExempt} 显式登记。</b>
 * 理由：BR-TAX-004 的引用保护是「被<b>任意</b>未删除文章引用」，而归属拦截器默认给
 * {@code article} 的 SELECT 追加 {@code author_id = 当前用户}，会让编辑看到「未被引用」
 * 而删掉别人正在用的标签。返回的只是 id 集合 / 布尔值，不含任何文章内容，
 * 不构成归属隔离的泄露面（INV-02 管的是文章内容可见性）。
 */
@Mapper
public interface TaxonomyReferenceMapper {

    /** #20 的 {@code in_use}：一次查出全部分类引用，避免逐个分类查一次（N+1）。 */
    @ArticleScopeExempt
    @Select("SELECT DISTINCT category_id FROM article WHERE deleted = 0")
    List<Long> selectReferencedCategoryIds();

    /** #24 标签列表的 {@code in_use}：article_tag 里不会残留已删除文章的引用，仍显式过滤一次。 */
    @ArticleScopeExempt
    @Select("SELECT DISTINCT at.tag_id FROM article_tag at "
            + "JOIN article a ON a.id = at.article_id WHERE a.deleted = 0")
    List<Long> selectReferencedTagIds();

    /** 改名 / 改父级 / 删除前的引用保护（TAX-01，持锁后调用）。 */
    @ArticleScopeExempt
    @Select("SELECT EXISTS(SELECT 1 FROM article WHERE category_id = #{categoryId} AND deleted = 0)")
    boolean categoryInUse(@Param("categoryId") long categoryId);

    /** 同上，标签（TAX-01）。 */
    @ArticleScopeExempt
    @Select("SELECT EXISTS(SELECT 1 FROM article_tag at "
            + "JOIN article a ON a.id = at.article_id "
            + "WHERE at.tag_id = #{tagId} AND a.deleted = 0)")
    boolean tagInUse(@Param("tagId") long tagId);
}
