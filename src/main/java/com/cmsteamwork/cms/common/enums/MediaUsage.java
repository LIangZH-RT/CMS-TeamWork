package com.cmsteamwork.cms.common.enums;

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
 * <p>按 AGENTS.md §4「枚举在库里与接口里是同一套英文代码」，本枚举是 media 与 article 共用的取值，
 * 故放在 {@code common/enums}（与 {@code AccountStatus}、{@code PermissionCode} 同处），
 * 由 E 维护、跨模块只读引用；media 模块不再另建一份。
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
