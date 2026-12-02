package com.cmsteamwork.cms.media.mapper;

import com.cmsteamwork.cms.media.dto.ArticleBasics;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * media 模块对 article 的只读查询（上传归属 / 状态校验用）。
 *
 * <p>表所有者是 C；这里只做 SELECT（见 AGENTS.md §4「表所有权」：只读不写他人表），用原生 SQL 直读
 * 以便拿到 {@code deleted} 原始值（不被 MP 逻辑删除过滤掉）。PR 里 @ C 知情。
 */
@Mapper
public interface ArticleReadMapper {

    ArticleBasics selectBasics(@Param("articleId") Long articleId);
}
