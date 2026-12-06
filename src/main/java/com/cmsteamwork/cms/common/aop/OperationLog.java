package com.cmsteamwork.cms.common.aop;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 系统操作日志标记（<b>归属 H</b>，SRS §6.7、BR-OPLOG-001～005、architecture.md §5.7）。
 *
 * <p>写在 Controller 的<b>写接口</b>方法上（POST / PUT / PATCH / DELETE）；读接口不记。
 * 由 {@link OperationLogAspect} 统一采集，业务代码<b>不得</b>直接写 {@code sys_operation_log}。
 *
 * <p>用法与文档一致：
 * <pre>{@code
 * @OperationLog(module = "ARTICLE", operation = "ARTICLE_DELETE",
 *               targetType = "ARTICLE", targetId = "#id")
 * }</pre>
 *
 * <p>{@code module} 与 {@code operation} 用字符串而不是枚举，是为了让注解读起来与
 * architecture §5.7 的示例逐字一致；取值分别由 {@code OplogModule} 与
 * {@code ^[A-Z][A-Z_]*$}（数据库 CHECK）约束。
 *
 * <p><b>不记请求体、不记密码、不记登录失败时尝试的登录名</b>（BR-OPLOG-003）：
 * 切面只读取方法、路径、客户端地址、结果码与耗时。
 */
// H：写接口上标这个，切面会统一记操作日志；读接口不用标。
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperationLog {

    /** 模块，取值见 {@code OplogModule}：AUTH / ARTICLE / REVIEW / TAX / MEDIA / USER。 */
    // 模块和操作类型都要和数据库 CHECK 对得上，写错不会静默入库。
    String module();

    /** 操作类型，如 {@code ARTICLE_DELETE}、{@code LOGIN}；必须匹配 {@code ^[A-Z][A-Z_]*$}。 */
    String operation();

    /** 目标类型，如 {@code ARTICLE} / {@code CATEGORY} / {@code USER}；批量操作留空。 */
    String targetType() default "";

    /**
     * 目标 ID 的 SpEL，从方法参数取值，如 {@code "#id"}。
     * 批量操作不填；求值失败或非正整数时按 {@code null} 处理（{@code target_id} 可空）。
     */
    // 目标 id 用 SpEL 从方法参数取，批量操作不填。
    String targetId() default "";
}
