package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.audit.entity.AuditLogEntity;
import com.cmsteamwork.cms.audit.mapper.AuditLogMapper;
import com.cmsteamwork.cms.common.AuditRuleViolationException;
import com.cmsteamwork.cms.common.enums.AuditAction;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 流程留痕写入器（<b>归属 H</b>，SRS §6.6、BR-AUDIT-001~005、INV-04）。
 *
 * <p>说明：H 的 {@code AuditWriter} 尚未合入，审核流必须与业务同事务写留痕（FR-AUDIT-001），
 * 因此先由 D 落一个<b>支持全部 7 类动作</b>的实现；H 合并后以 H 的版本为准，
 * 审核流与状态机都只依赖 {@link #append(AuditRecord)} 这一个入口。
 *
 * <p>三条不可让步的性质：
 * <ol>
 *   <li><b>只有 append</b>：本类与 {@link AuditLogMapper} 都没有 update / delete 方法；</li>
 *   <li><b>与业务同事务</b>：由调用方保证 {@code @Transactional}，本类不自己开事务；</li>
 *   <li><b>写入前校验条件必填</b>：数据库只放 3 条关键 CHECK，其余「哪类事件必须有哪些字段」
 *       在这里校验。违反说明调用方代码有错（不是用户输入问题），抛 {@link AuditRuleViolationException}
 *       → 统一 500，并整体回滚（api-spec §3.3、team-division.md §2.1 H）。</li>
 * </ol>
 *
 * <p>时间取注入的 UTC {@link Clock}，与 {@code MetaObjectFillHandler} 的口径一致（库里存 UTC，
 * 出口由 Jackson 换算 {@code +08:00}，api-spec §1.3）。
 *
 * <p>2026-12-04 扩展：支持 G 的 SUBMIT/WITHDRAW/RESCHEDULE 三类流程动作（SRS §6.6）。
 */
@Component
public class AuditWriter {

    private static final int REASON_MAX_LENGTH = 500;
    private static final String ACTOR_TYPE_USER = "USER";

    private final AuditLogMapper auditLogMapper;
    private final Clock clock;

    public AuditWriter(AuditLogMapper auditLogMapper, Clock clock) {
        this.auditLogMapper = auditLogMapper;
        this.clock = clock;
    }

    /**
     * 追加一条留痕。调用方必须已经在事务中（与状态迁移共同成功，SRS §5.6）。
     *
     * @throws AuditRuleViolationException 条件字段不满足（调用方代码错误，携带 AUD-01～AUD-08 规则编号）
     */
    public void append(AuditRecord record) {
        validate(record);

        AuditLogEntity row = new AuditLogEntity();
        row.setArticleId(record.articleId());
        row.setAction(record.action());
        row.setActorType(ACTOR_TYPE_USER);
        row.setActorId(record.actorId());
        row.setCreatedAt(LocalDateTime.now(clock));
        row.setReason(record.reason());
        row.setRejectCategoryCode(record.rejectCategory());
        row.setReviewStandardId(record.reviewStandardId());
        row.setPublishedAt(record.publishedAt());
        row.setScheduleFrom(record.scheduleFrom());
        row.setScheduleTo(record.scheduleTo());
        row.setRelatedSubmissionId(record.relatedSubmissionId());
        // 到期发布关联的审核通过记录属于 E 的定时任务（AUTO_PUBLISH），本 Writer 暂不支持
        row.setRelatedApprovalId(null);
        auditLogMapper.insert(row);
    }

    /**
     * SRS §6.6 的字段规则（AUD-01~08）。
     *
     * <p>审核通过 / 驳回必须记录审核标准版本与本轮提交；驳回另需类别与非空意见；
     * 下架需要非空原因；实际发布时间只允许出现在「审核通过且立即发布」。
     * 提交 / 撤回 / 改期是 G 的流程动作：提交和撤回只需要操作人，改期额外需要 from/to 都非空。
     */
    private void validate(AuditRecord record) {
        if (record.action() == null) {
            throw new AuditRuleViolationException("AUD-08", "留痕缺少操作类型");
        }
        if (record.articleId() <= 0) {
            throw new AuditRuleViolationException("AUD-08", "留痕缺少文章 ID");
        }
        if (record.actorId() == null) {
            throw new AuditRuleViolationException("AUD-08",
                    "用户留痕必须携带操作人账号 ID（BR-AUDIT-004）");
        }

        switch (record.action()) {
            case APPROVE -> {
                requireReviewStandard(record);
                requireRelatedSubmission(record);
                requireAbsent(record.reason(), "AUD-01", "审核通过不写入原因或意见");
                requireAbsent(record.rejectCategory(), "AUD-02", "审核通过不写入驳回类别");
                requireApprovePublishTime(record);
                requireAbsent(record.scheduleFrom(), "AUD-05", "审核通过不写入改期前后时间");
                requireAbsent(record.scheduleTo(), "AUD-05", "审核通过不写入改期前后时间");
            }
            case REJECT -> {
                requireReviewStandard(record);
                requireRelatedSubmission(record);
                requireReason(record.reason(), "AUD-01", "驳回意见");
                if (record.rejectCategory() == null || record.rejectCategory().isBlank()) {
                    throw new AuditRuleViolationException("AUD-02",
                            "驳回必须记录驳回类别（BR-CONTENT-005）");
                }
                requireAbsent(record.publishedAt(), "AUD-04", "驳回不写入实际发布时间");
                requireAbsent(record.scheduleFrom(), "AUD-05", "驳回不写入改期前后时间");
                requireAbsent(record.scheduleTo(), "AUD-05", "驳回不写入改期前后时间");
            }
            case UNPUBLISH -> {
                requireReviewStandard(record);
                requireReason(record.reason(), "AUD-01", "下架原因");
                requireAbsent(record.rejectCategory(), "AUD-02", "下架不写入驳回类别");
                requireAbsent(record.publishedAt(), "AUD-04", "下架不写入实际发布时间");
                requireAbsent(record.relatedSubmissionId(), "AUD-06", "下架不关联提交轮次");
                requireAbsent(record.scheduleFrom(), "AUD-05", "下架不写入改期前后时间");
                requireAbsent(record.scheduleTo(), "AUD-05", "下架不写入改期前后时间");
            }
            case SUBMIT, WITHDRAW -> {
                // 提交 / 撤回只需要操作人（actorId 上面已校验），不需要额外字段
                requireAbsent(record.reason(), "AUD-05", "提交 / 撤回不写入原因");
                requireAbsent(record.rejectCategory(), "AUD-05", "提交 / 撤回不写入驳回类别");
                requireAbsent(record.publishedAt(), "AUD-05", "提交 / 撤回不写入实际发布时间");
                requireAbsent(record.relatedSubmissionId(), "AUD-05", "提交 / 撤回不关联提交轮次");
                requireAbsent(record.scheduleFrom(), "AUD-05", "提交 / 撤回不写入改期前后时间");
                requireAbsent(record.scheduleTo(), "AUD-05", "提交 / 撤回不写入改期前后时间");
            }
            case RESCHEDULE -> {
                // 改期必须带变更前后时间（SRS §6.6 schedule_change）
                if (record.scheduleFrom() == null || record.scheduleTo() == null) {
                    throw new AuditRuleViolationException("AUD-05",
                            "改期留痕必须同时记录变更前后的预定发布时间");
                }
                requireAbsent(record.reason(), "AUD-05", "改期不写入原因");
                requireAbsent(record.rejectCategory(), "AUD-05", "改期不写入驳回类别");
                requireAbsent(record.publishedAt(), "AUD-05", "改期不写入实际发布时间");
                requireAbsent(record.relatedSubmissionId(), "AUD-05", "改期不关联提交轮次");
            }
            case AUTO_PUBLISH -> {
                // 到期自动发布：保留给 E 的定时任务，本 Writer 暂不实现
                throw new AuditRuleViolationException("AUD-08",
                        "AUTO_PUBLISH 由 E 的定时任务写入，本 Writer 暂不支持");
            }
        }
    }

    private void requireReviewStandard(AuditRecord record) {
        if (record.reviewStandardId() == null) {
            throw new AuditRuleViolationException("AUD-03",
                    "审核通过 / 驳回 / 下架必须记录审核标准版本（BR-AUDIT-005）");
        }
    }

    /**
     * AUD-06（schema.md §6.2）：{@code related_submission_id} 必须指向<b>同一篇文章</b>的<b>本轮</b> SUBMIT。
     *
     * <p>只判非空是不够的：传错文章、传上一轮的轮次，都会让「一次提交只能有一个审核结论」
     * 与「旧页面不能审新一轮」这两条约束在库里失效（SRS §5.6、BR-AUDIT-005）。
     * 唯一键 {@code uk_audit_submission_once} 只挡住「同一轮两次结论」，
     * 挡不住「拿 A 文章的轮次去核 B 文章」。
     */
    private void requireRelatedSubmission(AuditRecord record) {
        Long relatedSubmissionId = record.relatedSubmissionId();
        if (relatedSubmissionId == null) {
            throw new AuditRuleViolationException("AUD-06",
                    "审核通过 / 驳回必须关联管理员查看的提交轮次（BR-AUDIT-005）");
        }
        Long currentSubmissionId = auditLogMapper.selectCurrentSubmissionId(record.articleId());
        if (!relatedSubmissionId.equals(currentSubmissionId)) {
            throw new AuditRuleViolationException("AUD-06",
                    "关联的提交轮次不属于该文章的本轮提交（SRS §5.6）");
        }
    }

    /**
     * AUD-04 + SRS §6.6：审核通过并立即发布时实际发布时间必填；进入待发布时不得写入。
     *
     * <p>「立即发布」由 {@link AuditRecord#publishedImmediately()} 显式表达，不靠 {@code publishedAt} 是否为空反推——
     * 否则调用方漏传时只会静默入库。
     */
    private void requireApprovePublishTime(AuditRecord record) {
        if (record.publishedImmediately()) {
            if (record.publishedAt() == null) {
                throw new AuditRuleViolationException("AUD-04",
                        "审核通过并立即发布必须写入实际发布时间（SRS §6.6）");
            }
        } else if (record.publishedAt() != null) {
            throw new AuditRuleViolationException("AUD-04",
                    "审核通过但进入待发布时不写入实际发布时间（SRS §6.6）");
        }
    }

    private void requireReason(String reason, String ruleCode, String fieldName) {
        if (reason == null || reason.isBlank()) {
            throw new AuditRuleViolationException(ruleCode, fieldName + "必须非空（BR-AUDIT-003）");
        }
        if (reason.length() > REASON_MAX_LENGTH) {
            throw new AuditRuleViolationException(ruleCode,
                    fieldName + "超过 " + REASON_MAX_LENGTH + " 字符");
        }
    }

    private void requireAbsent(Object value, String ruleCode, String message) {
        if (value != null) {
            throw new AuditRuleViolationException(ruleCode, message + "（SRS §6.6 字段规则）");
        }
    }
}
