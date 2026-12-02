package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.media.dto.MediaView;
import com.cmsteamwork.cms.media.enums.MediaUsage;
import com.cmsteamwork.cms.security.RequiresPermission;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 媒体接口（E 负责，api-spec §10）：
 * <ul>
 *   <li>#28 {@code POST /api/articles/{id}/media} — 上传媒体（仅 EDITOR，需 {@code media:upload}）；</li>
 *   <li>#29 {@code GET /api/media/{mediaId}} — 媒体文件出口（OPTIONAL_AUTH，判权见 MediaAccessPolicy）；</li>
 *   <li>#43 {@code GET /api/media/{mediaId}/download} — 下载（判权同 #29，附件输出）。</li>
 * </ul>
 *
 * <p>#29 / #43 已由 B 登记在 {@code AuthzWhitelist.OPTIONAL_AUTH}，故此处不加 {@code @RequiresPermission}，
 * 启动期权限覆盖检查不会报“漏声明”。#28 是写接口，必须声明权限点。
 *
 * <p><b>TODO(H)</b>：#28 上传是写操作，按 architecture §5.7 / api-spec §17 应加 {@code @OperationLog}
 * （操作人取当前用户）。该注解由 H 定义，待 H 的 PR 合并后在此补上。
 */
@RestController
public class MediaController {

    private final MediaService mediaService;
    private final MediaAccessService mediaAccessService;

    public MediaController(MediaService mediaService, MediaAccessService mediaAccessService) {
        this.mediaService = mediaService;
        this.mediaAccessService = mediaAccessService;
    }

    /** #28 上传媒体并返回资源视图（201）。{@code usage} 非法 → 400。 */
    @PostMapping("/api/articles/{id}/media")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("media:upload")
    public ApiResponse<MediaView> upload(@PathVariable("id") long articleId,
                                         @RequestParam("usage") String usage,
                                         @RequestParam("file") MultipartFile file) {
        MediaUsage mediaUsage = MediaService.parseUsage(usage);
        if (mediaUsage == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return ApiResponse.ok(mediaService.upload(articleId, mediaUsage, file));
    }

    /** #29 媒体文件出口（内联输出，支持 Range）。任何判权拒绝一律 404。 */
    @GetMapping("/api/media/{mediaId}")
    public ResponseEntity<?> serve(@PathVariable("mediaId") long mediaId, HttpServletRequest request) {
        return mediaAccessService.serve(mediaId, true, request);
    }

    /** #43 媒体下载（附件输出，文件名用上传时原始文件名）。判权与 #29 完全一致。 */
    @GetMapping("/api/media/{mediaId}/download")
    public ResponseEntity<?> download(@PathVariable("mediaId") long mediaId, HttpServletRequest request) {
        return mediaAccessService.serve(mediaId, false, request);
    }
}
