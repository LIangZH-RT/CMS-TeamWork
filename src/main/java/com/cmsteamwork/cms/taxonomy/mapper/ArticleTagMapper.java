package com.cmsteamwork.cms.taxonomy.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文章-标签关联（<b>表所有者 F</b>，schema.md §4.5）。
 *
 * <p>{@code article_tag} 没有逻辑删除、也没有非主属性，不需要实体：只有
 * 「按文章整体替换」和「文章逻辑删除时物理删除」两种写法（BR-DEL-004）。
 * 两张表的外键都是 RESTRICT，所以必须先删关联、再标记删除文章。
 */
@Mapper
public interface ArticleTagMapper {

    @Delete("DELETE FROM article_tag WHERE article_id = #{articleId}")
    int deleteByArticleId(@Param("articleId") long articleId);

    @Insert("<script>"
            + "INSERT INTO article_tag (article_id, tag_id) VALUES "
            + "<foreach collection='tagIds' item='tagId' separator=','>(#{articleId}, #{tagId})</foreach>"
            + "</script>")
    int insertBatch(@Param("articleId") long articleId, @Param("tagIds") List<Long> tagIds);
}
