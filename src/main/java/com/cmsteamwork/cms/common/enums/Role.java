package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 角色（<b>归属 H</b> 的共享枚举，SRS §4.7、api-spec §4.1）。
 *
 * <p>数据库 {@code role.code} 与接口输出是<b>同一套英文代码</b>，不做中英映射（schema.md §1：
 * {@code @EnumValue} 直接映射）。中文名是数据行 {@code role.name} 的内容，不在枚举里硬编码成接口字段。
 */
public enum Role {

    /** 内容编辑：写自己的文章、提交审核，没有最终发布权限。 */
    EDITOR("EDITOR"),
    /** 管理员：审核、下架、管理分类与用户，不写文章（BR-ROLE-002）。 */
    ADMIN("ADMIN");

    @EnumValue
    private final String code;

    Role(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static Role fromCode(String code) {
        for (Role role : values()) {
            if (role.code.equals(code)) {
                return role;
            }
        }
        throw new IllegalArgumentException("未知的角色代码：" + code);
    }
}
