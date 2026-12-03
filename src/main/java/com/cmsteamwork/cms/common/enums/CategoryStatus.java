package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 分类状态（<b>归属 H</b> 的共享枚举，SRS BR-TAX-008、api-spec §4.1）。
 *
 * <p>F 在 taxonomy 模块先落地一份，供 #38 启停与 #20 的 {@code status} 过滤使用；
 * H 的 common PR 合并后以 H 的版本为准（与 {@code ErrorCode}、{@code AccountStatus} 的
 * 过渡方式一致）。库里与接口里是同一套英文代码，不做中英映射。
 */
public enum CategoryStatus {

    /** 启用：可被新建 / 编辑文章选用，前台导航可见。 */
    ENABLED("ENABLED"),
    /** 停用：不能被新选用、导航隐藏；已发布文章照常公开。 */
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    CategoryStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
