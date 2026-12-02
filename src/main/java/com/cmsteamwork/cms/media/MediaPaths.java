package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.common.enums.MediaUsage;

import java.nio.file.Path;

/**
 * 媒体存储路径的唯一生成 / 解析入口（architecture §4.2：路径拼接只在一处发生）。
 *
 * <p>相对路径形如 {@code <usageDir>/<storageKey>.<extension>}，例如 {@code cover/3f…a9.jpg}。
 * 所有对外暴露的 URL 走 {@code /api/media/{id}}，绝不暴露磁盘路径。
 */
public final class MediaPaths {

    private MediaPaths() {
    }

    public static String usageDir(MediaUsage usage) {
        return switch (usage) {
            case COVER -> "cover";
            case INLINE_IMAGE -> "inline";
            case AUDIO -> "audio";
        };
    }

    public static String relativePath(MediaUsage usage, String storageKey, String extension) {
        return usageDir(usage) + "/" + storageKey + "." + extension;
    }

    /** 把相对路径解析到根目录下，并校验不会逃逸出根目录（防 {@code ..} 穿越）。 */
    public static Path resolveWithin(Path root, String relativePath) {
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalArgumentException("媒体路径越界: " + relativePath);
        }
        return resolved;
    }
}
