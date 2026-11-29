package com.cmsteamwork.cms.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 登录失败计数（<b>表所有者 B</b>，schema.md §4.2、SRS §4.1.2）。
 *
 * <p>主键是<b>登录名</b>而不是账号 ID：不存在的登录名也要计数，
 * 否则“锁定行为是否存在”本身就会泄露账号是否存在（SRS §4.1.2 要求失败与锁定响应保持一致）。
 *
 * <p>{@code consecutive_failures} 在库里被约束为 0～4：到达第 5 次时计数归零并写入
 * {@code locked_until}，所以“5 次”这件事由 {@code LoginThrottleService} 的一次原子 UPSERT 表达，
 * 表里不会出现 5。
 */
@TableName("login_throttle")
public class LoginThrottle {

    @TableId(value = "username", type = IdType.INPUT)
    private String username;

    private Integer consecutiveFailures;

    private LocalDateTime lockedUntil;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Integer getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public void setConsecutiveFailures(Integer consecutiveFailures) {
        this.consecutiveFailures = consecutiveFailures;
    }

    public LocalDateTime getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(LocalDateTime lockedUntil) {
        this.lockedUntil = lockedUntil;
    }
}
