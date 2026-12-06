package com.cmsteamwork.cms.audit.dto;

import java.time.LocalDateTime;

/**
 * 预定时间变更（api-spec §4.13 {@code ScheduleChange}，<b>归属 H</b>）。
 * 只在 {@code RESCHEDULE} 留痕里出现，{@code from} 与 {@code to} 都非空。
 */
// H：改期留痕的前后时间。
public record ScheduleChangeView(LocalDateTime from, LocalDateTime to) {
}
