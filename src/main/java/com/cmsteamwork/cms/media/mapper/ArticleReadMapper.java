package com.cmsteamwork.cms.media.mapper;

import com.cmsteamwork.cms.media.dto.ArticleBasics;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * media 模块对 article 的只读查询（上传归属 / 状态校验用）。
 *
 * <p>表所有者是 C；这里只做 SELECT（见 team-division.md §3.5 第 1 条：只读联表可写在本模块
 * Mapper、且须在 PR 里 @ 表所有者），用原生 SQL 直读
 * 以便拿到 {@code deleted} 原始值（不被 MP 逻辑删除过滤掉）。PR 里 @ C 知情。
 */
@Mapper
public interface ArticleReadMapper {

    ArticleBasics selectBasics(@Param("articleId") Long articleId);
}
