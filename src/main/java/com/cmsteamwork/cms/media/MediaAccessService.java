package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.media.dto.MediaAccessRow;
import com.cmsteamwork.cms.media.storage.StorageService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourceRegion;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 媒体文件流式输出（#29 在线访问 / #43 下载，FR-MEDIA-002 / FR-MEDIA-005）。
 *
 * <p>判权在 {@link MediaAccessPolicy}（拒绝一律 404）；本类只负责把字节写出去：
 * <ul>
 *   <li>Content-Type 以服务端判定的真实格式为准（不继承请求头 / 扩展名）；</li>
 *   <li>{@code #29} 内联（inline），{@code #43} 附件（attachment），下载文件名用上传时原始文件名；</li>
 *   <li>支持 {@code Range}（音频拖动进度，206），非法 / 不可满足时回退 200 全量；</li>
 *   <li>流式输出，不把整份文件读进内存（FR-MEDIA-005 ③）；</li>
 *   <li>一律 {@code Cache-Control: no-store} + {@code X-Content-Type-Options: nosniff}，不缓存。</li>
 * </ul>
 */
@Service
public class MediaAccessService {

    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";

    private final MediaAccessPolicy accessPolicy;
    private final StorageService storageService;

    public MediaAccessService(MediaAccessPolicy accessPolicy, StorageService storageService) {
        this.accessPolicy = accessPolicy;
        this.storageService = storageService;
    }

    public ResponseEntity<?> serve(long mediaId, boolean inline, HttpServletRequest request) {
        MediaAccessRow row = accessPolicy.loadAndCheckReadable(mediaId);
        String relativePath = MediaPaths.relativePath(row.getMediaUsage(), row.getStorageKey(), row.getExtension());
        Resource resource = storageService.resource(relativePath);
        // 数据库行在但物理文件已被清理（任务尚未回收行 / 清理失败）→ 404
        if (resource == null) {
            throw ApiException.notFound();
        }

        MediaType mediaType = parseMediaType(row.getMimeType());
        String filename = row.getOriginalName();
        ContentDisposition disposition = inline
                ? ContentDisposition.inline().filename(filename, StandardCharsets.UTF_8).build()
                : ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build();

        long length;
        try {
            length = resource.contentLength();
        } catch (IOException e) {
            length = -1;
        }

        String rangeHeader = request.getHeader(HttpHeaders.RANGE);
        if (rangeHeader != null && length > 0) {
            try {
                List<HttpRange> ranges = HttpRange.parseRanges(rangeHeader);
                if (!ranges.isEmpty()) {
                    ResourceRegion region = ranges.get(0).toResourceRegion(resource);
                    long start = region.getPosition();
                    long end = start + region.getCount() - 1;
                    return applyCommon(ResponseEntity.status(HttpStatus.PARTIAL_CONTENT), mediaType, disposition)
                            .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + length)
                            .contentLength(region.getCount())
                            .body(region);
                }
            } catch (IllegalArgumentException ignored) {
                // Range 非法或不可满足 → 回退 200 全量
            }
        }

        ResponseEntity.BodyBuilder builder = applyCommon(ResponseEntity.ok(), mediaType, disposition);
        if (length > 0) {
            builder.contentLength(length);
        }
        return builder.body(resource);
    }

    private ResponseEntity.BodyBuilder applyCommon(ResponseEntity.BodyBuilder builder,
                                                   MediaType mediaType,
                                                   ContentDisposition disposition) {
        return builder
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(X_CONTENT_TYPE_OPTIONS, "nosniff")
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .cacheControl(CacheControl.noStore());
    }

    private MediaType parseMediaType(String mime) {
        if (mime == null || mime.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(mime);
        } catch (org.springframework.http.InvalidMediaTypeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
