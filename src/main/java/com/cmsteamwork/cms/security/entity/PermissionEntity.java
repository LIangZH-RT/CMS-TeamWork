package com.cmsteamwork.cms.security.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cmsteamwork.cms.common.enums.PermissionCode;

/**
 * 权限点实体（<b>表所有者 B</b>，schema.md §4.0）。
 *
 * <p>{@code permission} 表运行时只读（BR-RBAC-002）：27 行种子由迁移 V1 写入，
 * 应用账号只有 {@code SELECT}。要改权限点清单只能新增迁移，不能在运行时改。
 */
@TableName("permission")
public class PermissionEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 列 {@code code} 直接映射枚举（{@code @EnumValue}），库里与接口同一套字符串。 */
    private PermissionCode code;

    private String name;

    /** 分组展示用：ARTICLE / REVIEW / AUDIT / TAX / MEDIA / USER / OPLOG。 */
    private String module;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public PermissionCode getCode() {
        return code;
    }

    public void setCode(PermissionCode code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModule() {
        return module;
    }

    public void setModule(String module) {
        this.module = module;
    }
}
