package com.cmsteamwork.cms.article.enums;

import java.util.List;

/**
 * 文章在当前请求者视角下可执行的动作（api-spec §4.10、§4.11 的 {@code allowed_actions}，【补充】）。
 *
 * <p><b>它只是界面提示，不是权限判定</b>：真正的判定在 {@code @RequiresPermission} 切面（权限闸）、
 * 归属条件（归属闸）与状态机（状态闸）。前端据此决定按钮是否呈现，绕过它直接调接口仍然会被
 * 三道闸门拦下（SRS §4.4）。
 *
 * <p>取值与 openapi.yaml 的 {@code ArticleAction} 枚举逐字一致。
 */
public enum ArticleAction {

    EDIT,
    DELETE,
    SUBMIT,
    WITHDRAW,
    RESCHEDULE,
    UPLOAD_MEDIA,
    APPROVE,
    REJECT,
    UNPUBLISH;

    /** 列表 / 详情返回时的稳定顺序，避免同一篇文章两次请求出现不同排列。 */
    public static List<String> ordered(List<ArticleAction> actions) {
        return actions.stream().map(Enum::name).toList();
    }
}
