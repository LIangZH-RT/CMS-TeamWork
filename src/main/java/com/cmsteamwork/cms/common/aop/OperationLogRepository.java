package com.cmsteamwork.cms.common.aop;

import com.cmsteamwork.cms.common.aop.entity.SysOperationLogEntity;
import com.cmsteamwork.cms.common.aop.mapper.SysOperationLogMapper;
import com.cmsteamwork.cms.common.enums.OplogModule;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 系统操作日志的落库（<b>归属 H</b>）。
 *
 * <p><b>为什么与 {@link OperationLogWriter} 拆成两个 Bean：</b>
 * {@code @Async} 与 {@code @Transactional} 标在同一个方法上时，两个代理的先后顺序
 * 依赖 {@code Ordered} 的默认值，事务有可能在调用线程里先提交、异步线程再执行，
 * 于是日志写失败会影响业务、或事务根本不在异步线程里。拆开后顺序是确定的：
 * 异步代理先切到线程池，再进入本 Bean 的事务代理，在<b>独立线程、独立事务</b>里 INSERT
 * （architecture §5.7、BR-OPLOG-004）。
 *
 * <p>本类只做 INSERT，不提供 update / delete（BR-OPLOG-005、INV-04）。
 */
// H：真正 insert 的地方。REQUIRES_NEW 保证日志事务和业务事务分开。
@Component
public class OperationLogRepository {

    private final SysOperationLogMapper mapper;

    public OperationLogRepository(SysOperationLogMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(OperationLogRecord record) {
        // 只 insert。这个表不允许改和删，所以这里也不提供对应方法。
        SysOperationLogEntity row = new SysOperationLogEntity();
        row.setOperatorId(record.operatorId());
        row.setModule(OplogModule.from(record.module()));
        row.setOperation(record.operation());
        row.setTargetType(record.targetType());
        row.setTargetId(record.targetId());
        row.setHttpMethod(record.httpMethod());
        row.setRequestUri(record.requestUri());
        row.setClientIp(record.clientIp());
        row.setSuccess(record.success());
        row.setErrorCode(record.errorCode());
        row.setDurationMs(record.durationMs());
        row.setCreatedAt(record.createdAt());
        mapper.insert(row);
    }
}
