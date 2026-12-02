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
        // MP3: ID3 标签 或 MPEG-1/2/2.5 音频帧同步
        if ((header[0] == 0x49 && header[1] == 0x44 && header[2] == 0x33)
                || isMpegAudioFrameSync(header)) {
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
        // ISO BMFF (M4A)：4 字节长度 + "ftyp" + brand。
        // 只接受音频专用 brand。mp42 / isom 等通用 brand 同时也用于 MP4 视频，
        // 接受它们会让 .mp4 视频改名成 .m4a 后通过校验，违反 BR-MEDIA-002「本期不上传视频文件」。
        if (header.length >= 12 && header[4] == 0x66 && header[5] == 0x74 && header[6] == 0x79 && header[7] == 0x70) {
            String brand = new String(header, 8, 4, java.nio.charset.StandardCharsets.US_ASCII).trim();
            if (brand.startsWith("M4A") || brand.startsWith("M4B") || brand.startsWith("M4P")) {
                return M4A;
            }
        }
        return null;
    }

    /**
     * MPEG 音频帧同步：11 位全 1 同步字 + version ≠ 保留值 + layer ≠ 保留值 + bitrate ≠ 1111。
     *
     * <p>只看高 3 位（{@code 0xE0}）会把 ADTS-AAC 也判成 MP3：AAC 的同步字同样以 11 位全 1 开头。
     * 这里按 MP3 帧头的位定义做有效性校验（保留的 version / layer / bitrate 组合一律不算 MP3），
     * 能挡掉 layer 位为 00 的 ADTS 帧。仅靠前 3 字节无法完整区分两者，剩余情形由格式大类校验
     * （图片 / 音频）兜底——两者同属 AUDIO，不构成越权。
     */
    private static boolean isMpegAudioFrameSync(byte[] header) {
        if ((header[0] & 0xFF) != 0xFF || (header[1] & 0xE0) != 0xE0) {
            return false;
        }
        int version = (header[1] >> 3) & 0x03;   // 00 = MPEG-2.5, 01 = 保留, 10 = MPEG-2, 11 = MPEG-1
        int layer = (header[1] >> 1) & 0x03;     // 00 = 保留（ADTS-AAC 固定为 00）; 01/10/11 = Layer III/II/I
        int bitrate = (header[2] >> 4) & 0x0F;   // 1111 = 无效
        return version != 0x01 && layer != 0x00 && bitrate != 0x0F;
    }

    /**
     * 某格式接受的扩展名集合（小写，不含点），用于扩展名一致性校验。
     *
     * <p>严格对齐 BR-MEDIA-002 / BR-MEDIA-005 的白名单：图片 {@code jpg/jpeg/png/gif/webp}、
     * 音频 {@code mp3/m4a/wav/ogg}。不收录 {@code jpe/wave/oga/m4b/m4p} 这类别名——
     * SRS 没列出的扩展名不该在「不一致即 400」的校验里被当成合法。
     */
    public static Set<String> acceptedExtensions(String formatCode) {
        return switch (formatCode) {
            case JPEG -> Set.of("jpg", "jpeg");
            case PNG -> Set.of("png");
            case GIF -> Set.of("gif");
            case WEBP -> Set.of("webp");
            case MP3 -> Set.of("mp3");
            case M4A -> Set.of("m4a");
            case WAV -> Set.of("wav");
            case OGG -> Set.of("ogg");
            default -> Set.of();
        };
    }

    /**
     * 校验请求头声明的 Content-Type 与判定结果一致。声明为空时跳过（无可比对项）。
     *
     * <p>基准是字典里的 mime。只额外接受浏览器实际会发出的等价别名，且不收 {@code audio/aac}——
     * AAC 不在音频白名单里（BR-MEDIA-005 只允许 mp3/m4a/wav/ogg），接受它等于把白名单外的格式放进来。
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
            case M4A -> allowed.add("audio/x-m4a");
            case MP3 -> { allowed.add("audio/mp3"); allowed.add("audio/x-mp3"); }
            case OGG -> allowed.add("audio/x-ogg");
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
