package com.cmsteamwork.cms.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 媒体格式大类（对应 {@code media_format.media_kind} 列，E 维护）。
 *
 * <p>{@link MediaUsage} 与 {@code MediaKind} 必须匹配：
 * {@link MediaUsage#COVER} / {@link MediaUsage#INLINE_IMAGE} 只接受 {@link #IMAGE}，
 * {@link MediaUsage#AUDIO} 只接受 {@link #AUDIO}（MEDIA-01 → 40006）。
 */
public enum MediaKind {

    IMAGE("IMAGE"),
    AUDIO("AUDIO");

    @EnumValue
    private final String code;

    MediaKind(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static MediaKind fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (MediaKind kind : values()) {
            if (kind.code.equals(code)) {
                return kind;
            }
        }
        return null;
    }
}
