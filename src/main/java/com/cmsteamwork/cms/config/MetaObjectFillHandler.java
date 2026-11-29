package com.cmsteamwork.cms.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * MyBatis-Plus 自动填充（B 负责，schema.md §1“自动填充（v2）”条、SRS §7.2）。
 *
 * <p>{@code created_at} / {@code updated_at} 由这里统一写，业务代码不手写；
 * 时间一律存 <b>UTC</b>（schema.md §1：列类型 DATETIME(3)，存 UTC，接口层输出 +08:00）。
 *
 * <p>注意：文章状态迁移用 {@code LambdaUpdateWrapper} 且不传实体，MP 不触发填充，
 * 所以审核、发布不会改 {@code article.updated_at}（它的语义是“内容最后修改时间”）。
 */
@Component
public class MetaObjectFillHandler implements MetaObjectHandler {

    private static final String CREATED_AT = "createdAt";
    private static final String UPDATED_AT = "updatedAt";

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        strictInsertFill(metaObject, CREATED_AT, LocalDateTime.class, now);
        strictInsertFill(metaObject, UPDATED_AT, LocalDateTime.class, now);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        strictUpdateFill(metaObject, UPDATED_AT, LocalDateTime.class, LocalDateTime.now(ZoneOffset.UTC));
    }
}
