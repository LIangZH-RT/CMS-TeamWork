package com.cmsteamwork.cms.system;

import com.cmsteamwork.cms.common.ApiResponse;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.security.RequiresPermission;
import com.cmsteamwork.cms.system.dto.OperationLogView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统操作日志接口 #44（<b>归属 H</b>，api-spec §8.2）。
 *
 * <p>{@code GET /api/admin/operation-logs}：分页查询 {@code sys_operation_log}，
 * 权限点 {@code oplog:read}（只有管理员持有；编辑调用得到 404，与“无此接口”一致）。
 *
 * <p>筛选：操作人、模块、是否成功、时间范围；排序只允许 {@code created_at}。
 * 只读，<b>没有修改或删除日志的接口</b>（BR-OPLOG-005）。
 */
// H：#44 操作日志查询，只有管理员能看。
@RestController
@RequestMapping("/api/admin")
public class OperationLogController {

    private final OperationLogQueryService queryService;

    public OperationLogController(OperationLogQueryService queryService) {
        this.queryService = queryService;
    }

    /** #44 分页查询操作日志。 */
    // Controller 只收参数，具体校验交给 OperationLogFilter。
    @GetMapping("/operation-logs")
    @RequiresPermission("oplog:read")
    public ApiResponse<PageResult<OperationLogView>> list(
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize,
            @RequestParam(name = "operator_id", required = false) Long operatorId,
            @RequestParam(name = "module", required = false) String module,
            @RequestParam(name = "success", required = false) Boolean success,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "sort", required = false) List<String> sort) {

        OperationLogFilter filter = OperationLogFilter.of(
                operatorId, module, success, from, to, sort, page, pageSize);
        return ApiResponse.ok(queryService.list(filter));
    }
}
