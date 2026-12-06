package com.cmsteamwork.cms.system.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.cmsteamwork.cms.common.enums.Role;
import jakarta.validation.constraints.NotNull;

/**
 * #35 分配角色请求体（api-spec §9.3）。
 *
 * <p>只能传 {@code EDITOR} / {@code ADMIN} 两个值，由 {@link Role} 枚举校验（ck_role_code）。
 * 把编辑提升为管理员前，Service 层会检查「是否为名下有文章的编辑」（BR-ROLE-003、40910）。
 */
public record UserRoleRequest(
        @NotNull(message = "角色代码不能为空")
        @JsonProperty("role_code")
        Role roleCode
) {
}
