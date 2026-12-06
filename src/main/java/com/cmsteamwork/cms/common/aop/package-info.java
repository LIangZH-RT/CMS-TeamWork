/**
 * 系统操作日志横切（<b>归属 H</b>，architecture.md §3.1、§5.7）。
 *
 * <p>本包只依赖 {@code common/} 自己：注解、切面、异步派发、独立事务写入、实体与写入 Mapper。
 * 当前操作人由 {@code audit/AuditOperatorIdResolver} 实现本包的 {@link com.cmsteamwork.cms.common.aop.OperatorIdResolver}
 * 端口提供，因此这里<b>不 import 任何业务包</b>，符合「common 不依赖业务包」的硬规则。
 *
 * <p>切面顺序：{@code @Order(1)} 在权限切面 {@code @Order(2)} 之外，权限失败也留失败日志。
 * 写入：异步线程 + {@code REQUIRES_NEW}，失败不影响业务（BR-OPLOG-004）。
 */
package com.cmsteamwork.cms.common.aop;
