package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.media.dto.ArticleBasics;
import com.cmsteamwork.cms.media.dto.MediaView;
import com.cmsteamwork.cms.media.entity.MediaFile;
import com.cmsteamwork.cms.media.entity.MediaFormat;
import com.cmsteamwork.cms.media.enums.MediaKind;
import com.cmsteamwork.cms.media.enums.MediaUsage;
import com.cmsteamwork.cms.media.mapper.ArticleReadMapper;
import com.cmsteamwork.cms.media.mapper.MediaFileMapper;
import com.cmsteamwork.cms.media.mapper.MediaFormatMapper;
import com.cmsteamwork.cms.media.storage.StorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 媒体上传（api-spec §10.1，FR-MEDIA-001，BR-MEDIA-001/002/005/008）。
 *
 * <p>流程严格按架构 §4.2：<b>先校验 → 再落盘 → 后写行</b>。任何校验失败都不落盘、不建资源记录。
 * 写入顺序：先 {@code storage.store}（磁盘），成功后再 INSERT media_file；若 INSERT 失败，
 * 磁盘文件成为孤儿，由 24h 清理任务回收（不回滚已成功的磁盘写入）。
 */
@Service
public class MediaService {

    /** 允许上传并关联媒体的文章状态（FR-MEDIA-001 ①）。 */
    private static final Set<String> UPLOADABLE_STATUSES = Set.of("DRAFT", "REJECTED", "UNPUBLISHED");

    private final ArticleReadMapper articleReadMapper;
    private final MediaFormatMapper mediaFormatMapper;
    private final MediaFileMapper mediaFileMapper;
    private final StorageService storageService;

    public MediaService(ArticleReadMapper articleReadMapper,
                        MediaFormatMapper mediaFormatMapper,
                        MediaFileMapper mediaFileMapper,
                        StorageService storageService) {
        this.articleReadMapper = articleReadMapper;
        this.mediaFormatMapper = mediaFormatMapper;
        this.mediaFileMapper = mediaFileMapper;
        this.storageService = storageService;
    }

    /**
     * 上传媒体。
     *
     * <p>判序（api-spec §3）：认证 → 权限闸 → <b>归属闸 404</b> → 参数格式 400 → 状态闸 409 → 内容校验 400。
     * 归属必须排在 {@code usage} 格式与文件校验之前，否则非归属者能靠 400 与 404 的差别判断文章是否存在（INV-09）。
     *
     * @param rawUsage 表单原值，本方法内部解析；非法 → 400 PARAM_INVALID（排在归属判定之后）
     */
    @Transactional
    public MediaView upload(long articleId, String rawUsage, MultipartFile file) {
        CurrentUser user = CurrentUserHolder.require();

        // 1. 归属闸：文章不存在 / 已删除 / 不是本人 → 404（先于任何格式校验）
        ArticleBasics article = articleReadMapper.selectBasics(articleId);
        if (article == null || article.isDeleted()) {
            throw ApiException.notFound();
        }
        if (article.getAuthorId() == null || article.getAuthorId() != user.userId()) {
            throw ApiException.notFound();
        }

        // 2. 参数格式：usage 与 file 必填且合法 → 400
        MediaUsage usage = parseUsage(rawUsage);
        if (usage == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        long size = file.getSize();

        // 3. 状态闸：只允许草稿 / 驳回 / 已下架 → 409
        if (!UPLOADABLE_STATUSES.contains(article.getStatus())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }

        // 4. 按文件内容（魔数）判定真实格式：只读头部 16 字节，不把整份文件读进内存
        byte[] header = readHeader(file);
        String formatCode = MediaMagicDetector.detect(header);
        if (formatCode == null) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }
        MediaFormat format = mediaFormatMapper.selectById(formatCode);
        if (format == null) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }

        // 5. 用途与格式大类匹配（MEDIA-01）：图片类 ↔ IMAGE，音频 ↔ AUDIO
        if (!kindMatches(usage, format.getMediaKind())) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }

        // 6. 大小上限（V7 CHECK 约束：图片 5MB、音频 20MB；等于上限放行，超 1 字节拒绝）
        long maxBytes = usage == MediaUsage.AUDIO ? 20L * 1024 * 1024 : 5L * 1024 * 1024;
        if (size > maxBytes) {
            throw new ApiException(ErrorCode.MEDIA_TOO_LARGE);
        }

        // 7. 声明的 Content-Type / 扩展名与真实格式一致（不一致 → 400，不落盘）
        if (!MediaMagicDetector.isContentTypeConsistent(formatCode, file.getContentType(), format.getMimeType())) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }
        String declaredExt = MediaMagicDetector.extensionOf(file.getOriginalFilename());
        if (!declaredExt.isEmpty() && !MediaMagicDetector.acceptedExtensions(formatCode).contains(declaredExt)) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }

        // 8. 校验全部通过 → 落盘 → 写行
        String storageKey = UUID.randomUUID().toString();
        String relativePath;
        try (java.io.InputStream in = file.getInputStream()) {
            relativePath = storageService.store(usage, storageKey, format.getExtension(), in, size);
        } catch (IOException e) {
            throw new RuntimeException("媒体落盘失败: " + e.getMessage(), e);
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        MediaFile row = new MediaFile();
        row.setArticleId(articleId);
        row.setMediaUsage(usage);
        row.setFormatCode(formatCode);
        row.setStorageKey(storageKey);
        row.setSizeBytes(size);
        // 原始文件名为空时先用占位，拿到自增 id 后按 api-spec 回填为 {media_id}.{ext}
        row.setOriginalName(originalName.isEmpty() ? storageKey + "." + format.getExtension() : originalName);
        mediaFileMapper.insert(row);

        if (originalName.isEmpty()) {
            String fallback = row.getId() + "." + format.getExtension();
            MediaFile patch = new MediaFile();
            patch.setId(row.getId());
            patch.setOriginalName(fallback);
            mediaFileMapper.updateById(patch);
            row.setOriginalName(fallback);
        }

        return toView(row, format.getMimeType());
    }

    private boolean kindMatches(MediaUsage usage, MediaKind kind) {
        if (kind == null) {
            return false;
        }
        return switch (usage) {
            case COVER, INLINE_IMAGE -> kind == MediaKind.IMAGE;
            case AUDIO -> kind == MediaKind.AUDIO;
        };
    }

    /**
     * 只读文件头部用于魔数判定。
     *
     * <p>之前用 {@code file.getBytes()} 把整份文件读进 {@code byte[]}，只是为了看前 16 字节——
     * 一个 20 MB 的音频上传会额外占用 20 MB 堆内存，并发上传时直接压垮服务。
     * 这里只读 {@link MediaMagicDetector#HEADER_LEN} 字节，落盘时再重新打开流。
     */
    private byte[] readHeader(MultipartFile file) {
        try (java.io.InputStream in = file.getInputStream()) {
            return in.readNBytes(MediaMagicDetector.HEADER_LEN);
        } catch (IOException e) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
    }

    /** 去掉路径分隔符、首尾空白，截断到 255；为空返回空串（由调用方兜底）。 */
    private String sanitizeOriginalName(String name) {
        if (name == null) {
            return "";
        }
        String trimmed = name.trim();
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (slash >= 0) {
            trimmed = trimmed.substring(slash + 1);
        }
        trimmed = trimmed.replaceAll("[\\r\\n]", "");
        if (trimmed.isEmpty()) {
            return "";
        }
        return trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed;
    }

    private MediaView toView(MediaFile row, String mimeType) {
        MediaView view = new MediaView();
        view.setMediaId(row.getId());
        view.setArticleId(row.getArticleId());
        view.setUsage(row.getMediaUsage());
        view.setUrl("/api/media/" + row.getId());
        view.setMimeType(mimeType);
        view.setOriginalName(row.getOriginalName());
        view.setSize(row.getSizeBytes());
        view.setDownloadUrl("/api/media/" + row.getId() + "/download");
        view.setLinked(row.getLinkedAt() != null);
        view.setCreatedAt(row.getCreatedAt());
        return view;
    }

    /** 仅供 Controller 把表单字符串解析成枚举，非法返回 null（Controller 转 400）。 */
    public static MediaUsage parseUsage(String raw) {
        if (raw == null) {
            return null;
        }
        return MediaUsage.fromCode(raw.trim().toUpperCase(Locale.ROOT));
    }
}
