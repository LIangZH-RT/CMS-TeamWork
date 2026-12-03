package com.cmsteamwork.cms.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.audit.entity.AuditLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 留痕 Mapper（<b>表所有者 H</b>）。
 *
 * <p>刻意<b>只继承 {@link BaseMapper} 的 insert / select</b>，不声明任何 update / delete 方法：
 * 「留痕只增不改不删」先在接口这一层就没有写错的机会（INV-04、BR-AUDIT-001）。
 */
@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLogEntity> {

    /**
     * 当前提交轮次 = 该文章最近一条「提交审核」留痕的 ID（api-spec §4.10 {@code current_submission_id}）。
     *
     * <p>不存 {@code submitted_at} 列，轮次本身就是这条留痕（team-division.md §1.2）。
     * 返回 {@code null} 表示该文章从未提交过。
     */
    @Select("""
            SELECT id
              FROM audit_log
             WHERE article_id = #{articleId}
               AND action = 'SUBMIT'
             ORDER BY id DESC
             LIMIT 1
            """)
    Long selectCurrentSubmissionId(@Param("articleId") long articleId);
}
