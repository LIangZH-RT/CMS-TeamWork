package com.cmsteamwork.cms.media;

import java.util.Locale;
import java.util.Set;

/**
 * 按文件内容（魔数）判定真实格式，不依赖扩展名或请求头 Content-Type（BR-MEDIA-002）。
 *
 * <p>返回的格式代码与 {@code media_format.code}（迁移 V7 种子）一一对应：
 * {@code JPEG / PNG / GIF / WEBP / MP3 / M4A / WAV / OGG}。判定不出或不在白名单 → {@code null}。
 */
public final class MediaMagicDetector {

    public static final String JPEG = "JPEG";
    public static final String PNG = "PNG";
    public static final String GIF = "GIF";
    public static final String WEBP = "WEBP";
    public static final String MP3 = "MP3";
    public static final String M4A = "M4A";
    public static final String WAV = "WAV";
    public static final String OGG = "OGG";

    /** 至少要读这么多字节才能覆盖 ftyp / WEBP / WAV 的判定偏移。 */
    public static final int HEADER_LEN = 16;

    private MediaMagicDetector() {
    }

    public static String detect(byte[] header) {
        if (header == null || header.length < 4) {
            return null;
        }
        // JPEG: FF D8 FF
        if (header.length >= 3 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
            return JPEG;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (header.length >= 8 && (header[0] & 0xFF) == 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47
                && header[4] == 0x0D && header[5] == 0x0A && header[6] == 0x1A && header[7] == 0x0A) {
            return PNG;
        }
        // GIF: GIF8
        if (header[0] == 0x47 && header[1] == 0x49 && header[2] == 0x46 && header[3] == 0x38) {
            return GIF;
        }
        // OGG: OggS
        if (header[0] == 0x4F && header[1] == 0x67 && header[2] == 0x67 && header[3] == 0x53) {
            return OGG;
        }
        // MP3: ID3 标签 或 MPEG 帧同步（0xFF + 高 3 位全 1）
        if ((header[0] == 0x49 && header[1] == 0x44 && header[2] == 0x33)
                || ((header[0] & 0xFF) == 0xFF && (header[1] & 0xE0) == 0xE0)) {
            return MP3;
        }
        // RIFF 家族：需要 12 字节
        if (header.length >= 12 && header[0] == 0x52 && header[1] == 0x49 && header[2] == 0x46 && header[3] == 0x46) {
            if (header[8] == 0x57 && header[9] == 0x45 && header[10] == 0x42 && header[11] == 0x50) {
                return WEBP; // RIFF....WEBP
            }
            if (header[8] == 0x57 && header[9] == 0x41 && header[10] == 0x56 && header[11] == 0x45) {
                return WAV; // RIFF....WAVE
            }
        }
        // ISO BMFF (M4A)：4 字节长度 + "ftyp" + brand
        // 只认音频专用 brand。通用容器 brand（mp42 / isom / avc1 / iso2 …）同时被 MP4 视频使用，
        // 放行它就等于允许「mp4 改名为 .m4a 上传」，违反 BR-MEDIA-002 的真实格式校验。
        // 不在白名单内的 brand 落回 null（调用方按 40006 拒绝）。
        if (header.length >= 12 && header[4] == 0x66 && header[5] == 0x74 && header[6] == 0x79 && header[7] == 0x70) {
            String brand = new String(header, 8, 4, java.nio.charset.StandardCharsets.US_ASCII).trim();
            if (brand.startsWith("M4A") || brand.startsWith("M4B") || brand.startsWith("M4P")) {
                return M4A;
            }
        }
        return null;
    }

    /** 某格式接受的扩展名集合（小写，不含点），用于扩展名一致性校验。 */
    public static Set<String> acceptedExtensions(String formatCode) {
        return switch (formatCode) {
            case JPEG -> Set.of("jpg", "jpeg");
            case PNG -> Set.of("png");
            case GIF -> Set.of("gif");
            case WEBP -> Set.of("webp");
            case MP3 -> Set.of("mp3");
            case M4A -> Set.of("m4a", "m4b", "m4p");
            case WAV -> Set.of("wav", "wave");
            case OGG -> Set.of("ogg", "oga");
            default -> Set.of();
        };
    }

    /**
     * 校验请求头声明的 Content-Type 与判定结果一致。声明为空时跳过（无可比对项）。
     * 字典里登记的 mime 是基准，另放宽少量常见别名（如 audio/m4a、image/jpg）。
     */
    public static boolean isContentTypeConsistent(String formatCode, String declaredMimeType, String dictMimeType) {
        if (declaredMimeType == null || declaredMimeType.isBlank()) {
            return true;
        }
        String declared = declaredMimeType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        Set<String> allowed = new java.util.HashSet<>();
        if (dictMimeType != null) {
            allowed.add(dictMimeType.toLowerCase(Locale.ROOT));
        }
        switch (formatCode) {
            case JPEG -> allowed.add("image/jpg");
            case M4A -> { allowed.add("audio/m4a"); allowed.add("audio/x-m4a"); }
            case MP3 -> { allowed.add("audio/mp3"); allowed.add("audio/x-mp3"); }
            case OGG -> allowed.add("audio/ogg");
            default -> { }
        }
        return allowed.contains(declared);
    }

    /** 从原始文件名里取下划线后的扩展名（小写，不含点）；无扩展名返回空串。 */
    public static String extensionOf(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        String name = originalFilename;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
