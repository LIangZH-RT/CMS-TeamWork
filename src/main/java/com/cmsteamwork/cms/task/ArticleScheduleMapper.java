package com.cmsteamwork.cms.task;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * task 模块对 article 的<b>只读</b>查询（到期自动发布扫描用；
 * 见 team-division.md §3.5 第 1 条：只读联表可写在本模块 Mapper、且须在 PR 里 @ 表所有者）。
 *
 * <p>只查 id，不读正文 / 审核等敏感字段；条件固定为 {@code status='SCHEDULED' 且预定时间已到}。
 * PR 里 @ C / G 知情。F 的归属拦截器对“无 scope 的系统查询”应为空操作，不追加 author_id 条件。
 */
@Mapper
public interface ArticleScheduleMapper {

    List<Long> selectDueScheduledIds(@Param("now") LocalDateTime now);
}
