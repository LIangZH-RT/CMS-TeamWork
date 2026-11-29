package com.cmsteamwork.cms.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口所需权限点（B 负责，SRS BR-RBAC-003、api-spec §3.4，决策 D2）。
 *
 * <p>用法：写在 Controller 方法上，值是 SRS §4.7 的 {@code 资源:动作} 字符串。
 * <pre>{@code
 * @RequiresPermission("review:approve")
 * @PostMapping("/api/articles/{id}/approve")
 * public ApiResponse<...> approve(...) { ... }
 * }</pre>
 *
 * <p>三条约定：
 * <ul>
 *   <li><b>每个后台接口都要有</b>，否则应用启动失败（{@link PermissionCoverageChecker}）。
 *       只要求登录或匿名的接口登记在 {@link AuthzWhitelist} 里；</li>
 *   <li>值必须是 {@code PermissionCode} 里的代码之一，写错字在启动时就会失败，
 *       不会变成“这个接口谁都进不去”；</li>
 *   <li>判定的唯一实现是 {@link PermissionAspect}。<b>不要</b>在 Service 里再判一次角色，
 *       也不要使用 {@code @PreAuthorize}（本项目不引入 Spring Security）。</li>
 * </ul>
 *
 * <p>失败结果固定为 {@code 404}（不是 403）：见 SRS §4.4——权限闸与归属闸失败必须统一，
 * 否则请求者仅凭状态码就能分辨“文章存在但不是你的”和“你没有该权限”。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresPermission {

    /** 权限点代码，取值见 {@code com.cmsteamwork.cms.common.enums.PermissionCode}。 */
    String value();
}
