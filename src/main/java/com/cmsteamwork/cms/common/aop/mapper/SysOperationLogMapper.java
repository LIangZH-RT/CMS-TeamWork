package com.cmsteamwork.cms.common.aop.mapper;

import com.cmsteamwork.cms.common.aop.entity.SysOperationLogEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

/**
 * 系统操作日志的写入 Mapper（<b>表所有者 H</b>）。
 *
 * <p>刻意<b>不继承 {@code BaseMapper}</b>：那会同时暴露 update / delete。
 * 本接口只有 INSERT，查询走 {@code system/OperationLogQueryMapper}
 * （联表取操作人登录名），「只增不改不删」在编译期就成立（BR-OPLOG-005、INV-04）。
 *
 * <p>{@code module} 是 {@code OplogModule} 枚举，MyBatis 默认按枚举名写库；
 * 枚举名与数据库取值逐字相同（如 {@code ARTICLE}），不需要额外 TypeHandler。
 */
// H：只留 insert，不继承 BaseMapper，避免把 update/delete 也带进来。
@Mapper
public interface SysOperationLogMapper {

    /** 追加一条系统操作日志；失败只会发生在异步线程，由写入器吞掉并记录。 */
    @Insert("""
            INSERT INTO sys_operation_log (
                operator_id, module, operation, target_type, target_id,
                http_method, request_uri, client_ip, success, error_code,
                duration_ms, created_at
            ) VALUES (
                #{operatorId}, #{module}, #{operation}, #{targetType}, #{targetId},
                #{httpMethod}, #{requestUri}, #{clientIp}, #{success}, #{errorCode},
                #{durationMs}, #{createdAt}
            )
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysOperationLogEntity row);
}
