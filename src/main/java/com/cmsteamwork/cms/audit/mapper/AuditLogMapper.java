package com.cmsteamwork.cms.audit.mapper;

import com.cmsteamwork.cms.audit.entity.AuditLogEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 留痕 Mapper（<b>表所有者 H</b>）。
 *
 * <p>刻意<b>不继承 MyBatis-Plus 的 {@code BaseMapper}</b>：那会把 update / delete 一起带进来。
 * 本接口只声明 INSERT 与两条 SELECT，调用方在编译期就拿不到修改或删除留痕的方法，
 * 「留痕只增不改不删」不再只靠约定（INV-04、BR-AUDIT-001）。
 *
 * <p>{@code action} 是 {@code AuditAction} 枚举，MyBatis 默认按枚举名写库；
 * 枚举名与数据库取值逐字相同（如 {@code SUBMIT}），因此不需要额外 TypeHandler。
 */
// H：留痕只增不改，这里只留 insert 和两条 select。
@Mapper
public interface AuditLogMapper {

    /** 追加一条留痕；{@code createdAt} 由调用方用注入的 UTC Clock 写入。 */
    @Insert("""
            INSERT INTO audit_log (
                article_id, action, actor_type, actor_id, created_at, reason,
                reject_category_code, review_standard_id, published_at,
                schedule_from, schedule_to, related_approval_id, related_submission_id
            ) VALUES (
                #{articleId}, #{action}, #{actorType}, #{actorId}, #{createdAt}, #{reason},
                #{rejectCategoryCode}, #{reviewStandardId}, #{publishedAt},
                #{scheduleFrom}, #{scheduleTo}, #{relatedApprovalId}, #{relatedSubmissionId}
            )
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(AuditLogEntity row);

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

    /**
     * 校验「到期自动发布」关联的留痕确实是<b>同一篇文章</b>的审核通过（SRS §6.6、AUD-07）。
     *
     * <p>返回 {@code null} 表示该 ID 不存在或不是 {@code APPROVE}；
     * 「审核通过仍有效」（其后没有撤回）由到期发布任务在调用前判断。
     */
    @Select("""
            SELECT article_id
              FROM audit_log
             WHERE id = #{approvalId}
               AND action = 'APPROVE'
            """)
    Long selectApprovalArticleId(@Param("approvalId") long approvalId);
}
