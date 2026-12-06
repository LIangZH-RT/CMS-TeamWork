package com.cmsteamwork.cms.system.dto;

/**
 * 操作日志里的操作人（api-spec §4.3 {@code UserBrief}，<b>归属 H</b>，#44）。
 *
 * <p>匿名操作（登录失败、注册）没有操作人，外层 {@code operator} 为 {@code null}，
 * 因此本类只在有账号时构造。
 */
// H：操作日志里的操作人，只给 id 和登录名。
public record OperatorBriefView(Long id, String username) {
}
