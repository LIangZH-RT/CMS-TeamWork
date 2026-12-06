package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 留痕操作人类型（<b>归属 H</b> 的共享枚举，SRS §6.6、BR-AUDIT-004、api-spec §4.1）。
 *
 * <p>两类主体<b>不可互换，也不能只存其一</b>：
 * <ul>
 *   <li>{@link #USER}：必须带账号 ID（归属编辑、管理员）；</li>
 *   <li>{@link #SYSTEM}：必须不带账号 ID，当前只用于「到期自动发布」。</li>
 * </ul>
 *
 * <p>数据库 {@code audit_log.actor_type} 的取值与接口输出是同一套英文代码，
 * {@code @EnumValue} 让 MyBatis-Plus 直接读写 {@link #code()}，不做中英映射。
 */
// H：留痕操作人只有用户和系统两种，系统目前只给“到期自动发布”用。
public enum ActorType {

    /** 用户账号（归属编辑、管理员）。 */
    USER("USER"),
    /** 系统主体（只用于到期自动发布）。 */
    SYSTEM("SYSTEM");

    @EnumValue
    private final String code;

    ActorType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
