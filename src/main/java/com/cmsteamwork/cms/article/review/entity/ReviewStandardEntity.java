package com.cmsteamwork.cms.article.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 审核标准版本行（{@code review_standard}，<b>表所有者 D</b>，V8 迁移）。
 *
 * <p>当前版本 = {@code effective_from <= 服务端当前时间} 的最新一行（决策 Q10）。
 * 升级标准 = 追加一条只含 INSERT 的迁移（SRS §6.1.1）；审核请求不传版本号，
 * 由本服务取当前值写入留痕。
 */
@TableName("review_standard")
public class ReviewStandardEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 如 {@code CMS-CONTENT-REVIEW-1.0}。 */
    private String versionCode;

    private LocalDateTime effectiveFrom;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getVersionCode() {
        return versionCode;
    }

    public void setVersionCode(String versionCode) {
        this.versionCode = versionCode;
    }

    public LocalDateTime getEffectiveFrom() {
        return effectiveFrom;
    }

    public void setEffectiveFrom(LocalDateTime effectiveFrom) {
        this.effectiveFrom = effectiveFrom;
    }
}
