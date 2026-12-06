package com.cmsteamwork.cms.system.dto;

import com.cmsteamwork.cms.common.enums.AccountStatus;
import jakarta.validation.constraints.NotNull;

/**
 * #34 启停账号请求体（api-spec §9.2）。
 *
 * <p>只有 {@code ENABLED} / {@code DISABLED} 两个值，由 {@link AccountStatus} 枚举校验。
 * 不允许传 {@code LOCKED}——本期不暴露锁定状态（SRS §4.1.2 登录节流）。
 */
public record UserStatusRequest(
        @NotNull(message = "账号状态不能为空")
        AccountStatus status
) {
}
