package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 留痕操作类型（<b>归属 H</b> 的共享枚举，SRS §6.6、api-spec §4.1）。
 *
 * <p>说明：H 的 common PR 尚未合入，审核流需要写入「审核通过 / 驳回 / 下架」三类留痕，
 * 因此先由 D 按 SRS §6.6 的 7 类原样登记。**归属 H**：H 合入时以 H 的版本为准，
 * 或在本文件署名认领（TEAM-ACK，见 {@code doc/context/module-boundaries.md} §4 的例外条款）。
 *
 * <p>7 类里「到期自动发布」的操作人是系统，其余都是账号。审核流只写前四类中的三类，
 * 另两类（提交、撤回、改期）与系统留痕由 G / E 写入，但枚举必须完整，
 * 否则数据库 CHECK 的取值域与枚举会各说各话。
 */
public enum AuditAction {

    /** 提交审核（归属编辑）。 */
    SUBMIT("SUBMIT"),
    /** 审核通过（管理员）。 */
    APPROVE("APPROVE"),
    /** 驳回（管理员）。 */
    REJECT("REJECT"),
    /** 下架（管理员）。 */
    UNPUBLISH("UNPUBLISH"),
    /** 撤回（归属编辑）。 */
    WITHDRAW("WITHDRAW"),
    /** 改期（归属编辑）。 */
    RESCHEDULE("RESCHEDULE"),
    /** 到期自动发布（系统）。 */
    AUTO_PUBLISH("AUTO_PUBLISH");

    @EnumValue
    private final String code;

    AuditAction(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
