package com.cmsteamwork.cms.media.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.MediaKind;

/**
 * 媒体格式字典（<b>表所有者 E</b>，迁移 V7）。
 *
 * <p>运行期<b>只读</b>：只由迁移写入，本模块不提供写方法；
 * 上传时按魔数判定出的格式代码来这里查 mime / 扩展名。
 *
 * <p>大小上限不在此表（V7 无 {@code max_bytes} 列），由 V7 的 CHECK 约束按用途判定：
 * 图片 5MB、音频 20MB，对应逻辑在 {@code MediaService}。
 */
@TableName("media_format")
public class MediaFormat {

    /** 格式代码，同时是主键（JPEG / PNG / GIF / WEBP / MP3 / M4A / WAV / OGG）。 */
    @TableId(type = IdType.INPUT)
    private String code;

    /** 格式大类（IMAGE / AUDIO），与用途必须匹配。 */
    private MediaKind mediaKind;

    private String mimeType;

    /** 存储用扩展名（不含点），响应里下载文件名也以它为准。 */
    private String extension;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public MediaKind getMediaKind() {
        return mediaKind;
    }

    public void setMediaKind(MediaKind mediaKind) {
        this.mediaKind = mediaKind;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public String getExtension() {
        return extension;
    }

    public void setExtension(String extension) {
        this.extension = extension;
    }
}
