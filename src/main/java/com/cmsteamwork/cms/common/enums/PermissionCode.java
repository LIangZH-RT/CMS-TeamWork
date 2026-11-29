package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 权限点（<b>归属 H</b> 的共享枚举；SRS §4.7 的 27 个 {@code 资源:动作} 字符串）。
 *
 * <p>为什么做成枚举而不是裸字符串：
 * <ul>
 *   <li>{@code @RequiresPermission("article:create")} 里写错一个字，启动时的
 *       {@code PermissionCoverageChecker} / {@code PermissionCode.from} 会直接失败，
 *       而不是变成“这个接口谁都进不去”的线上事故；</li>
 *   <li>{@code permission} 表的 {@code code} 列与这里的 {@link #code()} 逐字对应，
 *       迁移 V1 的 27 行种子就是这张表的镜像（应用账号对该表只有 SELECT）。</li>
 * </ul>
 */
public enum PermissionCode {

    ARTICLE_CREATE("article:create", "ARTICLE", "创建文章"),
    ARTICLE_UPDATE("article:update", "ARTICLE", "编辑文章内容与媒体引用"),
    ARTICLE_DELETE("article:delete", "ARTICLE", "删除从未提交的草稿（含批量）"),
    ARTICLE_SUBMIT("article:submit", "ARTICLE", "提交审核"),
    ARTICLE_WITHDRAW("article:withdraw", "ARTICLE", "撤回待发布文章"),
    ARTICLE_RESCHEDULE("article:reschedule", "ARTICLE", "改期"),
    ARTICLE_READ("article:read", "ARTICLE", "读取文章详情、列表、计数"),
    ARTICLE_READ_ALL("article:read:all", "ARTICLE", "可见全部文章（归属闸 ALL 作用域）"),

    REVIEW_QUEUE("review:queue", "REVIEW", "查看审核队列"),
    REVIEW_APPROVE("review:approve", "REVIEW", "审核通过（含批量）"),
    REVIEW_REJECT("review:reject", "REVIEW", "驳回"),
    REVIEW_UNPUBLISH("review:unpublish", "REVIEW", "下架（含批量）"),

    AUDIT_READ("audit:read", "AUDIT", "查看文章留痕"),

    CATEGORY_READ("category:read", "TAX", "查看分类树"),
    CATEGORY_CREATE("category:create", "TAX", "创建分类"),
    CATEGORY_UPDATE("category:update", "TAX", "修改分类、启停、排序"),
    CATEGORY_DELETE("category:delete", "TAX", "删除分类"),
    TAG_READ("tag:read", "TAX", "查看标签"),
    TAG_CREATE("tag:create", "TAX", "创建标签"),
    TAG_UPDATE("tag:update", "TAX", "修改标签"),
    TAG_DELETE("tag:delete", "TAX", "删除标签"),

    MEDIA_UPLOAD("media:upload", "MEDIA", "上传媒体"),

    USER_READ("user:read", "USER", "查看用户列表"),
    USER_STATUS("user:status", "USER", "启用 / 停用账号"),
    USER_ASSIGN_ROLE("user:assign-role", "USER", "分配角色"),
    ROLE_READ("role:read", "USER", "查看角色与权限点"),

    OPLOG_READ("oplog:read", "OPLOG", "查看系统操作日志");

    @EnumValue
    private final String code;
    private final String module;
    private final String label;

    PermissionCode(String code, String module, String label) {
        this.code = code;
        this.module = module;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String module() {
        return module;
    }

    public String label() {
        return label;
    }

    /**
     * 按代码取权限点。注解里写错字时抛 {@link IllegalArgumentException}，
     * 由启动检查暴露成“部署失败”，而不是运行期静默放行或静默拒绝。
     */
    public static PermissionCode from(String code) {
        for (PermissionCode permissionCode : values()) {
            if (permissionCode.code.equals(code)) {
                return permissionCode;
            }
        }
        throw new IllegalArgumentException("未知的权限点代码：" + code);
    }
}
