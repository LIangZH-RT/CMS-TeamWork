package com.cmsteamwork.cms.common;

/**
 * 统一错误码（<b>归属 H</b>，见 team-division.md §2.1 H；api-spec §3.3 全表）。
 *
 * <p>B 在 M0 骨架里先落地全表（H 的 common PR 合并后以 H 的版本为准）。
 * 取值规则固定为 {@code code = HTTP 状态码 × 100 + 序号}，这样 HTTP 状态码与业务码永远不会互相矛盾。
 *
 * <p>三条与安全相关的口径（SRS §4.4、api-spec §3.2、INV-09）：
 * <ul>
 *   <li>权限闸与归属闸失败<b>一律</b> {@link #NOT_FOUND}，响应体与“资源不存在”逐字节一致；</li>
 *   <li>{@code 403} <b>只</b>用于 CSRF，不新增 403 业务码；</li>
 *   <li>{@code 401} 只用于“未登录 / 会话失效”，不携带任何目标资源的信息。</li>
 * </ul>
 */
public enum ErrorCode {

    OK(0, 200, "OK"),

    /** 参数或请求体格式不合法。 */
    PARAM_INVALID(40000, 400, "参数校验失败"),
    /** 请求包含系统字段或未定义字段（X-STATE-01、TU-13）。 */
    FIELD_NOT_WRITABLE(40001, 400, "请求包含不可写字段"),
    /** 登录名不符合 3～32 位 ASCII 字母、数字或下划线。 */
    USERNAME_INVALID(40002, 400, "登录名不合法"),
    /** 密码不符合 8～64 个 Unicode 码点，或全空白。 */
    PASSWORD_INVALID(40003, 400, "密码不合法"),
    CONTENT_REJECTED(40004, 400, "正文违规"),
    MEDIA_REFERENCE_INVALID(40005, 400, "媒体引用不合法"),
    MEDIA_TYPE_INVALID(40006, 400, "媒体格式不合法"),
    MEDIA_TOO_LARGE(40007, 400, "媒体文件超过上限"),
    REFERENCE_INVALID(40008, 400, "分类或标签不存在"),
    SCHEDULE_TIME_INVALID(40009, 400, "预定时间不合法"),
    SUBMISSION_ID_INVALID(40010, 400, "提交轮次标识不合法"),
    REJECT_CATEGORY_INVALID(40011, 400, "驳回类别不合法"),
    REASON_REQUIRED(40012, 400, "必须填写原因或意见"),
    CONFIRM_REQUIRED(40013, 400, "缺少二次确认标记"),
    ARTICLE_INCOMPLETE(40014, 400, "文章必填内容缺失"),
    CATEGORY_DISABLED(40015, 400, "分类已停用"),
    CATEGORY_DEPTH_EXCEEDED(40016, 400, "分类层级超限"),
    BATCH_SIZE_INVALID(40017, 400, "批量条目数量不合法"),
    SORT_FIELD_INVALID(40018, 400, "排序字段不合法"),

    /** 未登录、会话过期或已登出。 */
    UNAUTHENTICATED(40100, 401, "未登录或会话已失效"),
    /** 登录名不存在、密码错误、账号被锁定或已停用，四种情况响应完全相同。 */
    LOGIN_FAILED(40101, 401, "登录名或密码错误"),

    /** CSRF 令牌缺失或不匹配。403 只用于这一种情况。 */
    CSRF_INVALID(40300, 403, "CSRF 令牌缺失或不匹配"),

    /** 资源不存在 / 无权限 / 不是你的资源，统一响应体。 */
    NOT_FOUND(40400, 404, "资源不存在"),

    STATE_CONFLICT(40900, 409, "当前文章状态不允许此操作"),
    SUBMISSION_STALE(40901, 409, "提交轮次已变化"),
    SCHEDULE_ALREADY_DUE(40902, 409, "原预定时间已到达"),
    ARTICLE_HAS_AUDIT_TRAIL(40903, 409, "草稿曾经提交过，不能删除"),
    TAXONOMY_IN_USE(40904, 409, "分类或标签已被引用"),
    USERNAME_TAKEN(40905, 409, "登录名已存在"),
    NAME_DUPLICATE(40906, 409, "名称重复"),
    VERSION_CONFLICT(40907, 409, "文章版本已变化"),
    CATEGORY_HAS_CHILDREN(40908, 409, "分类仍有子分类"),
    LAST_ADMIN(40909, 409, "必须保留至少一个启用的管理员"),
    ROLE_CHANGE_FORBIDDEN(40910, 409, "名下有文章的内容编辑不能提升为管理员"),

    INTERNAL_ERROR(50000, 500, "服务端异常");

    private final int code;
    private final int httpStatus;
    private final String message;

    ErrorCode(int code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public int code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String message() {
        return message;
    }
}
