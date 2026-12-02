package com.cmsteamwork.cms.media.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 媒体文件清理失败的重试任务（<b>表所有者 E</b>，迁移 V7）。
 *
 * <p>物理文件删除在事务提交后执行（不回滚业务，见 architecture §4.2 / §6.2）；
 * 一旦删除失败，就写一行到这里，由 {@code MediaCleanupTask} 按指数退避重试。
 * 业务行（{@code media_file}）已经删除，不会恢复。
 *
 * <p>字段与 V7 列对齐：{@code storage_path} / {@code attempts} / {@code first_failed_at}
 * 用 {@code @TableField} 显式映射（Java 字段名与列名不同）；{@code firstFailedAt} 只在
 * 首次失败时写入，重试不更新（对齐 V7 语义）。
 */
@TableName("media_purge_job")
public class MediaPurgeJob {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 相对 {@code cms.storage.root} 的路径，例如 {@code cover/uuid.jpg}；唯一。 */
    @TableField("storage_path")
    private String relativePath;

    @TableField("attempts")
    private Integer attemptCount;

    private String lastError;

    /** 首次失败时间（V7 语义：只记首次，重试不更新）。 */
    private LocalDateTime firstFailedAt;

    private LocalDateTime nextAttemptAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRelativePath() {
        return relativePath;
    }

    public void setRelativePath(String relativePath) {
        this.relativePath = relativePath;
    }

    public Integer getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(Integer attemptCount) {
        this.attemptCount = attemptCount;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public LocalDateTime getFirstFailedAt() {
        return firstFailedAt;
    }

    public void setFirstFailedAt(LocalDateTime firstFailedAt) {
        this.firstFailedAt = firstFailedAt;
    }

    public LocalDateTime getNextAttemptAt() {
        return nextAttemptAt;
    }

    public void setNextAttemptAt(LocalDateTime nextAttemptAt) {
        this.nextAttemptAt = nextAttemptAt;
    }
}
