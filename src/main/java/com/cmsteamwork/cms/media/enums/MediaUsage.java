package com.cmsteamwork.cms.media.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 媒体用途（对应 {@code media_file.media_usage} 列，E 维护）。
 *
 * <ul>
 *   <li>{@link #COVER} — 封面图，对应 {@code article.cover_media_id}；</li>
 *   <li>{@link #INLINE_IMAGE} — 正文内联图片，引用写在 Markdown 正文里；</li>
 *   <li>{@link #AUDIO} — 文章音频，对应 {@code article.audio_media_id}。</li>
 * </ul>
 *
 * <p>共享枚举本应位于 {@code common/enums}（H 维护），当前 H 尚未合入，E 先在本域内自维护一份，
 * 待 H 的 {@code common} 版本合入后再对齐，避免本模块编译依赖未就绪产物。
 */
public enum MediaUsage {

    COVER("COVER"),
    INLINE_IMAGE("INLINE_IMAGE"),
    AUDIO("AUDIO");

    @EnumValue
    private final String code;

    MediaUsage(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static MediaUsage fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (MediaUsage usage : values()) {
            if (usage.code.equals(code)) {
                return usage;
            }
        }
        return null;
    }
}
