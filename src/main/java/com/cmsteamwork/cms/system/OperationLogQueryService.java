package com.cmsteamwork.cms.system;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.common.enums.OplogModule;
import com.cmsteamwork.cms.system.dto.OperationLogView;
import com.cmsteamwork.cms.system.dto.OperatorBriefView;
import com.cmsteamwork.cms.system.mapper.OperationLogQueryMapper;
import com.cmsteamwork.cms.system.query.OperationLogRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * #44 系统操作日志查询（<b>归属 H</b>，api-spec §8.2、FR-OPLOG-002、BR-OPLOG-005）。
 *
 * <p>只读、只分页；<b>不提供修改或删除日志的接口</b>。与 #19 的文章留痕是两张表、
 * 两种生命周期（系统日志独立事务、尽力写入；留痕与业务同事务）。
 */
@Service
public class OperationLogQueryService {

    private final OperationLogQueryMapper queryMapper;

    public OperationLogQueryService(OperationLogQueryMapper queryMapper) {
        this.queryMapper = queryMapper;
    }

    @Transactional(readOnly = true)
    public PageResult<OperationLogView> list(OperationLogFilter filter) {
        // 分页查 sys_operation_log，联表拿操作人登录名。
        Page<OperationLogRow> page = new Page<>(filter.getPage(), filter.getPageSize());
        IPage<OperationLogRow> result = queryMapper.selectPage(page, filter);

        List<OperationLogView> items = new ArrayList<>(result.getRecords().size());
        for (OperationLogRow row : result.getRecords()) {
            items.add(toView(row));
        }
        return new PageResult<>(items, (int) result.getCurrent(), (int) result.getSize(), result.getTotal());
    }

    private OperationLogView toView(OperationLogRow row) {
        // 匿名操作 operator 返回 null，其它字段直接映射。
        OperatorBriefView operator = row.getOperatorId() == null
                ? null
                : new OperatorBriefView(row.getOperatorId(), row.getOperatorUsername());
        return new OperationLogView(
                row.getId(),
                operator,
                OplogModule.from(row.getModule()),
                row.getOperation(),
                row.getTargetType(),
                row.getTargetId(),
                row.getHttpMethod(),
                row.getRequestUri(),
                row.getClientIp(),
                Boolean.TRUE.equals(row.getSuccess()),
                row.getErrorCode(),
                row.getDurationMs() == null ? 0 : row.getDurationMs(),
                row.getCreatedAt());
    }
}
