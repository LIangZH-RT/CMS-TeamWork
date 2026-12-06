package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 系统操作日志模块（<b>归属 H</b> 的共享枚举，SRS §6.7、api-spec §4.1 / §4.17）。
 *
 * <p>取值与 {@code sys_operation_log.module} 的 CHECK 约束逐字相同：
 * {@code AUTH / ARTICLE / REVIEW / TAX / MEDIA / USER}。
 * 注意 {@code OPLOG} <b>不是</b>可写入的模块值：它只是权限点与接口分组，
 * 查询操作日志本身是 GET，不记操作日志（BR-OPLOG-001）。
 */
// H：操作日志的模块值。和 sys_operation_log 的 CHECK 一致，OPLOG 本身不是模块。
public enum OplogModule {

    /** 认证：登录成功、登录失败、登出。 */
    AUTH("AUTH"),
    /** 文章内容写路径。 */
    ARTICLE("ARTICLE"),
    /** 审核动作。 */
    REVIEW("REVIEW"),
    /** 分类与标签。 */
    TAX("TAX"),
    /** 媒体上传。 */
    MEDIA("MEDIA"),
    /** 用户管理与角色分配。 */
    USER("USER");

    @EnumValue
    private final String code;

    OplogModule(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    /**
     * 按代码取模块。查询参数非法时由调用方转成 {@code 400 PARAM_INVALID}；
     * 注解里写错字时抛 {@link IllegalArgumentException}，由切面记录错误并跳过写入。
     */
    public static OplogModule from(String code) {
        // 查询参数走这里校验；注解里写错则由切面记错误日志后跳过。
        if (code != null) {
            String normalized = code.trim();
            for (OplogModule module : values()) {
                if (module.code.equals(normalized)) {
                    return module;
                }
            }
        }
        throw new IllegalArgumentException("未知的操作日志模块：" + code);
    }
}
