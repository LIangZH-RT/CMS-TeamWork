package com.cmsteamwork.cms.common.aop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.OplogModule;

import java.time.LocalDateTime;

/**
 * 系统操作日志行（{@code sys_operation_log}，<b>表所有者 H</b>，V10 迁移）。
 *
 * <p>本实体只用于 INSERT 与查询：系统操作日志<b>只增不改不删</b>（BR-OPLOG-005、INV-04），
 * 因此服务层不提供 update / delete 方法。
 *
 * <p>不存操作人登录名（由 {@code operator_id} 决定，存了就是传递依赖），
 * 也不存请求体、密码或登录失败时尝试的登录名（BR-OPLOG-003）。
 */
// H：sys_operation_log 的实体，字段和 V10 迁移一一对应。
@TableName("sys_operation_log")
public class SysOperationLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人；匿名（登录失败、注册）为 {@code null}。 */
    private Long operatorId;

    /** 取值域见 {@link OplogModule}，{@code @EnumValue} 让 MP 读写 {@code code()}。 */
    // 存的是 OplogModule 的 code。
    private OplogModule module;

    /** 如 {@code ARTICLE_DELETE}、{@code LOGIN_FAILED}；数据库 CHECK 限制为大写字母与下划线。 */
    private String operation;

    private String targetType;

    private Long targetId;

    private String httpMethod;

    /** 不含查询串（SRS §6.7）。 */
    private String requestUri;

    private String clientIp;

    private Boolean success;

    /** 失败时的业务码；成功为 {@code null}。 */
    // 成功时 error_code 为 null；失败必须有业务码。
    private Integer errorCode;

    private Integer durationMs;

    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    public OplogModule getModule() {
        return module;
    }

    public void setModule(OplogModule module) {
        this.module = module;
    }

    public String getOperation() {
        return operation;
    }

    public void setOperation(String operation) {
        this.operation = operation;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public void setTargetId(Long targetId) {
        this.targetId = targetId;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public String getRequestUri() {
        return requestUri;
    }

    public void setRequestUri(String requestUri) {
        this.requestUri = requestUri;
    }

    public String getClientIp() {
        return clientIp;
    }

    public void setClientIp(String clientIp) {
        this.clientIp = clientIp;
    }

    public Boolean getSuccess() {
        return success;
    }

    public void setSuccess(Boolean success) {
        this.success = success;
    }

    public Integer getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(Integer errorCode) {
        this.errorCode = errorCode;
    }

    public Integer getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Integer durationMs) {
        this.durationMs = durationMs;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
