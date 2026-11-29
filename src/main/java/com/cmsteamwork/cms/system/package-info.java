/**
 * 系统管理（<b>归属 G</b>，操作日志查询部分归 H）。
 *
 * <p>本包暂为空，由 G 在 M2 落地：用户列表 #33、启停 #34、分配角色 #35、
 * 角色与权限点只读 #36 / #37（决策 T8 由 B 移交 G）。
 *
 * <p>与 B 的接口约定：G 改 {@code user.status} / {@code user.role_id} 时<b>必须</b>调用
 * B 的 {@code UserService}，不自建 {@code user} 的写 Mapper——{@code user} 表的所有者是 B
 * （team-division.md §1.3）。改完不需要通知会话：B 的 {@code AuthInterceptor}
 * 每个请求都按 {@code user_id} 查一次状态与角色，被操作账号的下一次请求即生效（BR-USER-001、BR-RBAC-005）。
 */
package com.cmsteamwork.cms.system;
