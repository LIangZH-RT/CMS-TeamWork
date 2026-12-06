package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.audit.dto.AuditLogView;
import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 文章留痕接口 #19（<b>归属 H</b>，api-spec §8.1）。
 *
 * <p>{@code GET /api/articles/{id}/audit-logs}：按操作时间正序返回该文章全部留痕，不分页。
 * 权限点 {@code audit:read}：编辑与管理员都持有，但归属 scope 决定编辑只能取到自己的文章
 * （管理员持有 {@code article:read:all}，scope 为 ALL）。<b>没有修改或删除留痕的接口。</b>
 */
// H：#19 文章留痕接口，只读，没有修改和删除。
@RestController
@RequestMapping("/api/articles")
public class AuditLogController {

    private final AuditLogQueryService auditLogQueryService;

    public AuditLogController(AuditLogQueryService auditLogQueryService) {
        this.auditLogQueryService = auditLogQueryService;
    }

    /** #19 查看文章留痕；不存在、他人文章统一 404。 */
    // audit:read 两个角色都有；编辑只能看自己的文章，管理员看全部。
    @GetMapping("/{id}/audit-logs")
    @RequiresPermission("audit:read")
    public ApiResponse<List<AuditLogView>> list(@PathVariable("id") long articleId) {
        return ApiResponse.ok(auditLogQueryService.listByArticle(articleId));
    }
}
