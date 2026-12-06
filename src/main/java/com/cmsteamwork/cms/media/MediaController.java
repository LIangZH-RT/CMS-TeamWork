package com.cmsteamwork.cms.media;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.aop.OperationLog;
import com.cmsteamwork.cms.media.dto.MediaView;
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
 * <p>操作日志（architecture.md §5.7、BR-OPLOG-001）：#28 上传标了 {@link OperationLog}，
 * 模块 {@code MEDIA}。目标取上传成功的 {@code media_id}（来自返回值），失败时为空仍记一条失败记录。
 * #29 / #43 是 GET 读出口，不记（SRS BR-OPLOG-001：只读请求不记录）。
 */
@RestController
public class MediaController {

    private final MediaService mediaService;
    private final MediaAccessService mediaAccessService;

    public MediaController(MediaService mediaService, MediaAccessService mediaAccessService) {
        this.mediaService = mediaService;
        this.mediaAccessService = mediaAccessService;
    }

    /**
     * #28 上传媒体并返回资源视图（201）。
     *
     * <p><b>两个参数都声明为 {@code required = false}</b>：闸门顺序是「归属 404 → 参数 400 → 状态 409」
     * （api-spec §2.3、INV-09），而 Spring MVC 在调用 Controller 之前完成参数绑定。若写成必填，
     * 「缺 usage / 缺 file」会在绑定阶段直接 400，早于归属闸，按状态码差异就能探测他人文章是否存在。
     * 改为可选后，缺失与非法值都落到 Service 的参数闸（{@code 40000}），与归属 404 的先后才真正成立。
     *
     * <p>唯一的例外是容器层面的 {@code MaxUploadSizeExceededException}（解析 multipart 时就已超限），
     * api-spec §2.3 的 v2.6 注已接受它先于归属闸。
     */
    @PostMapping("/api/articles/{id}/media")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission("media:upload")
    @OperationLog(module = "MEDIA", operation = "MEDIA_UPLOAD",
            targetType = "MEDIA", targetId = "#result?.data()?.mediaId()")
    public ApiResponse<MediaView> upload(@PathVariable("id") long articleId,
                                         @RequestParam(value = "usage", required = false) String usage,
                                         @RequestParam(value = "file", required = false) MultipartFile file) {
        return ApiResponse.ok(mediaService.upload(articleId, usage, file));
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
