package com.cmsteamwork.cms.common.aop;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 系统操作日志的异步派发（<b>归属 H</b>，SRS BR-OPLOG-004、architecture.md §5.7）。
 *
 * <p>切面在请求线程里组装好 {@link OperationLogRecord} 后调用本类；本类通过
 * {@code @Async("operationLogExecutor")} 切到独立线程池，再调用
 * {@link OperationLogRepository#insert} 在独立事务里写库。
 *
 * <p>写入失败<b>只写应用日志，不影响业务结果</b>（BR-OPLOG-004）：
 * 异步线程里的任何异常都在这里吞掉并记录，业务请求早已返回。
 * 线程池满时按「尽力写入」丢弃，也不阻塞业务（{@link OperationLogAsyncConfig}）。
 */
// H：异步写操作日志。这里只负责把记录丢到线程池，失败也不回传业务。
@Component
public class OperationLogWriter {

    private static final Logger log = LoggerFactory.getLogger(OperationLogWriter.class);

    private final OperationLogRepository repository;

    public OperationLogWriter(OperationLogRepository repository) {
        this.repository = repository;
    }

    @Async("operationLogExecutor")
    public void write(OperationLogRecord record) {
        // 独立线程里写，失败只打应用日志；业务早就返回了，不能因为日志失败再报错。
        try {
            repository.insert(record);
        } catch (RuntimeException ex) {
            // 日志写失败不是业务失败：不向请求线程传播，不改变 HTTP 响应
            log.error("系统操作日志写入失败（业务已返回，忽略）：operation={} uri={}",
                    record.operation(), record.requestUri(), ex);
        }
    }
}
