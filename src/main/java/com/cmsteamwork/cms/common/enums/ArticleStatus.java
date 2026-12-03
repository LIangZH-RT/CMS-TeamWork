package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 文章状态（<b>归属 H</b> 的共享枚举，SRS §5.1、api-spec §4.1）。
 *
 * <p>说明：H 的 common PR 尚未合入，审核流需要这个枚举才能落地，因此先由 D 按
 * api-spec §4.1 原样登记；H 合并后以 H 的版本为准，<b>不要</b>在别处复制一份。
 *
 * <p>数据库 {@code article.status} 与接口输出是<b>同一套英文代码</b>，不做中英映射。
 * 枚举常量名与库里的取值逐字相同，{@code @EnumValue} 让 MyBatis-Plus 直接读写 {@link #code()}。
 */
public enum ArticleStatus {

    /** 草稿：正在创建或修改，尚未提交。 */
    DRAFT("DRAFT"),
    /** 待审核：已提交，等待管理员审核。 */
    PENDING_REVIEW("PENDING_REVIEW"),
    /** 驳回：审核不通过，等待编辑按驳回意见修改后重新提交。 */
    REJECTED("REJECTED"),
    /** 待发布：审核通过，等待预定发布时间到达。 */
    SCHEDULED("SCHEDULED"),
    /** 已发布：已经对博客前台公开。 */
    PUBLISHED("PUBLISHED"),
    /** 已下架：曾经发布，被管理员下架，当前不再公开。 */
    UNPUBLISHED("UNPUBLISHED");

    @EnumValue
    private final String code;

    ArticleStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
