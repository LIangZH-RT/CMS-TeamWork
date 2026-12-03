package com.cmsteamwork.cms.article.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.ArticleStatus;

import java.time.LocalDateTime;

/**
 * 文章记录（<b>表所有者 C</b>，迁移 V5、V11；api-spec §4.10、SRS §7.2）。
 *
 * <p>两条与本实体直接相关的硬规则：
 * <ul>
 *   <li><b>{@code status} 不由内容写路径修改</b>：本类的持久化方法只写内容字段，
 *       状态列的写入口是 {@code ArticleRepository#transitionStatus}（INV-01、X-STATE-01）；</li>
 *   <li><b>逻辑删除</b>：{@code deleted} 为 0 或本行 id（{@code @TableLogic}），
 *       所有查询都视已删除行为不存在（BR-DEL-002）。</li>
 * </ul>
 *
 * <p>{@code published_at} 保留「本次实际发布时间」，下架期间不重置（SRS §5.5）；
 * {@code updated_at} 的语义是<b>内容最后修改时间</b>，状态迁移不改它。
 */
@TableName("article")
public class ArticleEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属编辑，创建时写入，此后不可修改（INV-08）。 */
    private Long authorId;

    private Long categoryId;

    private String title;

    /** 未填写为 {@code ""}，不自动截取正文（SRS §7.2）。 */
    private String excerpt;

    /** Markdown 原文，不存渲染后的 HTML（INV-06）。 */
    private String content;

    private Long coverMediaId;

    private Long audioMediaId;

    private LocalDateTime scheduledPublishTime;

    private ArticleStatus status;

    private LocalDateTime publishedAt;

    /** 逻辑删除标记：0 = 未删除，非 0 = 本行 id。 */
    @TableLogic(value = "0", delval = "id")
    private Long deleted;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 内容版本号（乐观锁）：创建为 0，每次内容保存成功 +1，流程动作不变。 */
    private Integer version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public void setAuthorId(Long authorId) {
        this.authorId = authorId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExcerpt() {
        return excerpt;
    }

    public void setExcerpt(String excerpt) {
        this.excerpt = excerpt;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Long getCoverMediaId() {
        return coverMediaId;
    }

    public void setCoverMediaId(Long coverMediaId) {
        this.coverMediaId = coverMediaId;
    }

    public Long getAudioMediaId() {
        return audioMediaId;
    }

    public void setAudioMediaId(Long audioMediaId) {
        this.audioMediaId = audioMediaId;
    }

    public LocalDateTime getScheduledPublishTime() {
        return scheduledPublishTime;
    }

    public void setScheduledPublishTime(LocalDateTime scheduledPublishTime) {
        this.scheduledPublishTime = scheduledPublishTime;
    }

    public ArticleStatus getStatus() {
        return status;
    }

    public void setStatus(ArticleStatus status) {
        this.status = status;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public Long getDeleted() {
        return deleted;
    }

    public void setDeleted(Long deleted) {
        this.deleted = deleted;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}
