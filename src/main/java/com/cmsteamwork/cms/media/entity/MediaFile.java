package com.cmsteamwork.cms.media.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.MediaUsage;

import java.time.LocalDateTime;

/**
 * 媒体资源记录（<b>表所有者 E</b>，迁移 V7）。
 *
 * <p>一行 = 一个已落盘的物理文件。关键语义：
 * <ul>
 *   <li>{@code linkedAt == null}：上传成功但尚未被文章引用（孤儿），满 24h 由定时任务清理；</li>
 *   <li>{@code linkedAt != null}：已被文章引用，访问权限随文章状态走（{@code MediaAccessPolicy}）；</li>
 *   <li>引用被移除 / 替换 / 文章删除时，<b>同一事务内删行</b>，物理文件在事务提交后再删（失败进 {@code media_purge_job} 重试）。</li>
 * </ul>
 *
 * <p>{@code articleId} 一旦写入不可改派（BR-MEDIA-008）。
 */
@TableName("media_file")
public class MediaFile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long articleId;

    /** 用途（COVER / INLINE_IMAGE / AUDIO），上传时确定，不可改。 */
    private MediaUsage mediaUsage;

    /** 指向 {@code media_format.code}，决定 mime / 扩展名 / 大小上限。 */
    private String formatCode;

    /** 系统生成的 UUID，落盘文件名的主体（不含扩展名）。 */
    private String storageKey;

    /** 上传时的原始文件名，供下载时使用；为空时由服务端用 {@code {media_id}.{ext}} 兜底。 */
    private String originalName;

    private Long sizeBytes;

    /** 首次被文章引用的时间；NULL = 未关联。 */
    private LocalDateTime linkedAt;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public MediaUsage getMediaUsage() {
        return mediaUsage;
    }

    public void setMediaUsage(MediaUsage mediaUsage) {
        this.mediaUsage = mediaUsage;
    }

    public String getFormatCode() {
        return formatCode;
    }

    public void setFormatCode(String formatCode) {
        this.formatCode = formatCode;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(Long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public LocalDateTime getLinkedAt() {
        return linkedAt;
    }

    public void setLinkedAt(LocalDateTime linkedAt) {
        this.linkedAt = linkedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
