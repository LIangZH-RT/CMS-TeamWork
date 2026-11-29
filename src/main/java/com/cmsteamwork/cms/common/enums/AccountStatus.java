package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 账号状态（<b>归属 H</b> 的共享枚举，SRS BR-USER-001、api-spec §4.1）。
 *
 * <p>停用账号的登录按普通失败处理（统一 401），已有会话在下一次请求返回 401
 * ——这两件事都由 B 的 {@code AuthService} / {@code AuthInterceptor} 每请求查状态实现。
 */
public enum AccountStatus {

    /** 启用。 */
    ENABLED("ENABLED"),
    /** 停用。 */
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    AccountStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
