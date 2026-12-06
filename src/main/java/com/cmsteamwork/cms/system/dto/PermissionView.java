package com.cmsteamwork.cms.system.dto;

import com.cmsteamwork.cms.common.enums.PermissionCode;

/**
 * #37 权限点视图项（api-spec §10.2）。
 *
 * <p>只读返回：code（接口输出用）、module（分组展示）、label（中文说明）。
 * 与 {@link PermissionCode} 枚举的三项完全对应，但这是接口契约层，
 * 不把枚举泄露到前端（枚举归属 H）。
 */
public record PermissionView(
        String code,
        String module,
        String label
) {
    public static PermissionView from(PermissionCode code) {
        return new PermissionView(code.code(), code.module(), code.label());
    }
}
