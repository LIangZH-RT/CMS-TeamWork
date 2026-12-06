package com.cmsteamwork.cms.system.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cmsteamwork.cms.system.OperationLogFilter;
import com.cmsteamwork.cms.system.query.OperationLogRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * #44 操作日志只读 Mapper（<b>表所有者 H</b>，只 SELECT）。
 *
 * <p>与写入用的 {@code SysOperationLogMapper} 分开：本表只增不改不删（BR-OPLOG-005、INV-04），
 * 查询侧不出现任何写方法。
 *
 * <p>分页由 MyBatis-Plus 的分页插件处理；count 与列表共用同一段 WHERE，
 * 因此 {@code total} 是筛选后的结果集（api-spec §1.5）。
 */
// H：#44 的只读分页查询，不提供改/删日志的方法。
@Mapper
public interface OperationLogQueryMapper {

    /**
     * @param page   分页参数（页码、每页条数）
     * @param filter 已校验的筛选与排序条件
     */
    IPage<OperationLogRow> selectPage(IPage<OperationLogRow> page,
                                      @Param("filter") OperationLogFilter filter);
}
