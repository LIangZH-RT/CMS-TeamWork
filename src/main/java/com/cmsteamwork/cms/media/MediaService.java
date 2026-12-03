package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.auth.CurrentUser;
import com.cmsteamwork.cms.auth.CurrentUserHolder;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.MediaKind;
import com.cmsteamwork.cms.common.enums.MediaUsage;
import com.cmsteamwork.cms.media.dto.ArticleBasics;
import com.cmsteamwork.cms.media.dto.MediaView;
import com.cmsteamwork.cms.media.entity.MediaFile;
import com.cmsteamwork.cms.media.entity.MediaFormat;
import com.cmsteamwork.cms.media.mapper.ArticleReadMapper;
import com.cmsteamwork.cms.media.mapper.MediaFileMapper;
import com.cmsteamwork.cms.media.mapper.MediaFormatMapper;
import com.cmsteamwork.cms.media.storage.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 媒体上传（api-spec §10.1，FR-MEDIA-001，BR-MEDIA-001/002/005/008）。
 *
 * <p>流程严格按架构 §4.2：<b>先校验 → 再落盘 → 后写行</b>。任何校验失败都不落盘、不建资源记录。
 * 写入顺序：先 {@code storage.store}（磁盘），成功后再 INSERT media_file；若 INSERT 失败，
 * 磁盘文件成为孤儿，由 24h 清理任务回收（不回滚已成功的磁盘写入）。
 *
 * <p><b>闸门顺序固定为「归属 404 → 参数 400 → 状态 409 → 格式/大小 400」</b>（api-spec §3、INV-09）。
 * 参数校验必须在归属闸之后，否则不同状态码的差异会泄露文章是否存在。
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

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

    @Transactional
    public MediaView upload(long articleId, String usage, MultipartFile file) {
        CurrentUser user = CurrentUserHolder.require();

        // 闸门顺序是安全语义（api-spec §3、INV-09）：归属 404 → 参数 400 → 状态 409 → 格式/大小 400。
        // 归属闸必须先于任何参数校验：若先解析 usage，则「非法 usage 得 400、合法 usage 得 404」
        // 的差异本身就成了探测「这篇文章是否存在」的侧信道。

        // 1. 归属闸：文章不存在 / 已删除 / 不是本人 → 404（与「资源不存在」逐字节一致）
        ArticleBasics article = articleReadMapper.selectBasics(articleId);
        if (article == null || article.isDeleted()) {
            throw ApiException.notFound();
        }
        if (article.getAuthorId() == null || article.getAuthorId() != user.userId()) {
            throw ApiException.notFound();
        }

        // 2. 参数闸：usage 缺失或非法、文件缺失或为空 → 400
        MediaUsage mediaUsage = parseUsage(usage);
        if (mediaUsage == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        long size = file.getSize();

        // 3. 状态闸：文章状态不允许上传 → 409
        if (!UPLOADABLE_STATUSES.contains(article.getStatus())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }

        // 4. 按文件内容（魔数）判定真实格式：只读头部 16 字节，不把整个文件读进堆
        byte[] header = readHeader(file, MediaMagicDetector.HEADER_LEN);
        String formatCode = MediaMagicDetector.detect(header);
        if (formatCode == null) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }
        MediaFormat format = mediaFormatMapper.selectById(formatCode);
        if (format == null) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }

        // 5. 用途与格式大类匹配（MEDIA-01）：图片类 ↔ IMAGE，音频 ↔ AUDIO
        if (!kindMatches(mediaUsage, format.getMediaKind())) {
            throw new ApiException(ErrorCode.MEDIA_TYPE_INVALID);
        }

        // 6. 大小上限（V7 CHECK 约束：图片 5MB、音频 20MB；等于上限放行，超 1 字节拒绝）
        long maxBytes = mediaUsage == MediaUsage.AUDIO ? 20L * 1024 * 1024 : 5L * 1024 * 1024;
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

        // 8. 校验全部通过 → 落盘 → 写行。落盘走流式拷贝，不把整个文件驻留堆（音频最大 20MB）
        String storageKey = UUID.randomUUID().toString();
        String relativePath;
        try (InputStream in = file.getInputStream()) {
            relativePath = storageService.store(mediaUsage, storageKey, format.getExtension(), in, size);
        } catch (IOException | IllegalStateException e) {
            // 磁盘 / 容器故障不是请求参数问题：统一按 500 处理，与 readHeader 的同一异常保持同一语义。
            // 常见起因：多部件临时文件已被容器删除、存储目录不可写。日志留堆栈，响应体由 ApiResponse 屏蔽细节。
            log.error("媒体落盘失败: articleId={}", articleId, e);
            throw new ApiException(ErrorCode.INTERNAL_ERROR);
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        MediaFile row = new MediaFile();
        row.setArticleId(articleId);
        row.setMediaUsage(mediaUsage);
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
     * 只读文件头 {@code maxBytes} 字节供魔数判定（文件更短时返回实际长度）。
     *
     * <p>用 {@link MultipartFile#getInputStream()} 而不是 {@code getBytes()}：后者把整个文件读进堆，
     * 音频最大 20MB，只为了前 16 字节太浪费。按 Servlet 规范 {@code Part.getInputStream()} 每次调用
     * 都返回新流，因此这里读头与第 8 步落盘各开一次流是安全的。
     */
    private byte[] readHeader(MultipartFile file, int maxBytes) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(maxBytes);
        } catch (IOException | IllegalStateException e) {
            // 与第 8 步落盘同一语义：读不到字节是服务端 / 容器故障，不是参数错误
            log.error("读取上传文件头失败: name={}", file.getOriginalFilename(), e);
            throw new ApiException(ErrorCode.INTERNAL_ERROR);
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
        view.setDownloadUrl("/api/media/" + row.getId() + "/download");
        view.setMimeType(mimeType);
        view.setOriginalName(row.getOriginalName());
        view.setSize(row.getSizeBytes());
        // 上传响应时刻的关联状态：刚上传一律 false，需 C 保存引用（syncReferences）后才为 true
        view.setLinked(row.getLinkedAt() != null);
        view.setCreatedAt(row.getCreatedAt());
        return view;
    }

    /** 仅供本类把表单字符串解析成枚举，非法返回 null（调用方转 400）。 */
    private static MediaUsage parseUsage(String raw) {
        if (raw == null) {
            return null;
        }
        return MediaUsage.fromCode(raw.trim().toUpperCase(Locale.ROOT));
    }
}
