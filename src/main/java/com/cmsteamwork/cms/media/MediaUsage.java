package com.cmsteamwork.cms.media;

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
 * <p>放在 {@code media/}：全部消费者都在 media 模块与 task 模块的媒体清理任务里（均为 E 负责），
 * 按 {@code team-division.md} §3.5 第 4 条，只有真正跨模块共享的枚举才归入 {@code common/}（由 H 维护）；
 * 本枚举不满足该条件，进 {@code common/} 就成了在对方包里新增类。将来 C 需要引用时，
 * 由 H 在自己的 PR 里迁入 {@code common/enums}。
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
