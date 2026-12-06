package com.cmsteamwork.cms.audit.mapper;

import com.cmsteamwork.cms.audit.query.LatestTrailRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * 最近驳回 / 下架的窗口查询（<b>表所有者 H</b>，只 SELECT）。
 *
 * <p>这是「分组取最新」而不是 N+1：对一批已经过归属过滤、已经分页的文章 ID 做一次
 * {@code ROW_NUMBER()} 查询，返回每篇最多一行（architecture.md §5.6、SRS §7.2（3））。
 *
 * <p>调用方必须传入<b>过滤后</b>的文章 ID 列表；不能先查全量留痕再过滤，
 * 否则会通过「返回了不属于我的文章的原因」泄露内容（BR-SEARCH-003 同类风险）。
 */
// H：最近驳回/下架的窗口查询，输入是已经过滤好的文章 id。
@Mapper
public interface LatestTrailQueryMapper {

    /** 一批文章的「最近一次驳回或下架」，跨类型取最新。 */
    List<LatestTrailRow> selectLatestEvents(@Param("ids") Collection<Long> ids);

    /** 单篇文章某类事件（{@code REJECT} / {@code UNPUBLISH}）的最新一条。 */
    LatestTrailRow selectLatestByAction(@Param("articleId") long articleId,
                                        @Param("action") String action);
}
