package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.audit.entity.AuditLogEntity;
import com.cmsteamwork.cms.audit.mapper.AuditLogMapper;
import com.cmsteamwork.cms.common.AuditRuleViolationException;
import com.cmsteamwork.cms.common.enums.ActorType;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 流程留痕写入器（<b>归属 H</b>，SRS §6.6、BR-AUDIT-001～005、INV-04）。
 *
 * <p>三条不可让步的性质：
 * <ol>
 *   <li><b>只有 append</b>：本类与 {@link AuditLogMapper} 都没有 update / delete 方法；</li>
 *   <li><b>与业务同事务</b>：由调用方（提交 / 审核 / 改期 / 发布 Service）保证 {@code @Transactional}，
 *       本类不自己开事务；任一步失败整体回滚（FR-AUDIT-001、SRS §5.6）；</li>
 *   <li><b>写入前校验条件必填</b>：数据库只放 3 条关键 CHECK，其余「哪类事件必须有哪些字段」
 *       在这里按 7 类事件逐项校验。违反说明调用方代码有错（不是用户输入问题），
 *       抛 {@link AuditRuleViolationException} → 统一 500，并整体回滚
 *       （api-spec §3.3、team-division.md §2.1 H）。</li>
 * </ol>
 *
 * <p>操作人分 {@code USER} / {@code SYSTEM} 两种主体（BR-AUDIT-004）：用户事件必须带账号 ID，
 * 系统事件必须不带，且当前只有「到期自动发布」是系统事件。
 *
 * <p>时间取注入的 UTC {@link Clock}，与 {@code MetaObjectFillHandler} 的口径一致
 * （库里存 UTC，出口由 Jackson 换算 {@code +08:00}，api-spec §1.3）。
 */
// H：留痕写入入口。业务都走 append，不在别的地方直接写 audit_log。
@Component
public class AuditWriter {

    private static final int REASON_MAX_LENGTH = 500;
    private static final int REJECT_CATEGORY_MAX_LENGTH = 32;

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
        // 先按事件类型校验必填字段，再 insert；校验不过说明调用方写错了。
        validate(record);

        AuditLogEntity row = new AuditLogEntity();
        row.setArticleId(record.articleId());
        row.setAction(record.action());
        row.setActorType(record.actorType().code());
        row.setActorId(record.actorId());
        row.setCreatedAt(LocalDateTime.now(clock));
        row.setReason(record.reason());
        row.setRejectCategoryCode(record.rejectCategory());
        row.setReviewStandardId(record.reviewStandardId());
        row.setPublishedAt(record.publishedAt());
        row.setScheduleFrom(record.scheduleFrom());
        row.setScheduleTo(record.scheduleTo());
        row.setRelatedApprovalId(record.relatedApprovalId());
        row.setRelatedSubmissionId(record.relatedSubmissionId());
        auditLogMapper.insert(row);
    }

    /**
     * SRS §6.6 的字段规则（AUD-01～08，schema §6.2）。
     *
     * <p>7 类事件各自的必填项：
     * 提交 / 撤回无额外字段；改期必须有前后时间；审核通过 / 驳回必须有标准版本与本轮提交
     * （驳回另需类别与意见）；下架必须有原因；到期自动发布必须有实际发布时间与关联审核通过留痕。
     */
    private void validate(AuditRecord record) {
        // 七类事件分别卡字段，数据库只兜底三条 CHECK，剩下的规则都在这里。
        if (record.action() == null) {
            throw new AuditRuleViolationException("AUD-08", "留痕缺少操作类型");
        }
        if (record.articleId() <= 0) {
            throw new AuditRuleViolationException("AUD-08", "留痕缺少文章 ID");
        }
        requireActor(record);

        switch (record.action()) {
            case SUBMIT, WITHDRAW -> {
                requireNoReviewConclusion(record);
                requireNoSchedule(record);
                requireNoAutoPublishLink(record);
            }
            case RESCHEDULE -> {
                if (record.scheduleFrom() == null || record.scheduleTo() == null) {
                    throw new AuditRuleViolationException("AUD-05",
                            "改期必须记录变更前后时间（SRS §6.6）");
                }
                requireNoReviewConclusion(record);
                requireNoAutoPublishLink(record);
            }
            case APPROVE -> {
                requireStandard(record);
                requireRelatedSubmission(record);
                requireAbsent(record.reason(), "AUD-01", "审核通过不写入原因或意见");
                requireAbsent(record.rejectCategory(), "AUD-02", "审核通过不写入驳回类别");
                requireNoSchedule(record);
                requireNoAutoPublishLink(record);
                requireApprovePublishTime(record);
            }
            case REJECT -> {
                requireStandard(record);
                requireRelatedSubmission(record);
                requireReason(record.reason(), "AUD-01", "驳回意见");
                requireRejectCategory(record.rejectCategory());
                requireAbsent(record.publishedAt(), "AUD-04", "驳回不写入实际发布时间");
                requireNoSchedule(record);
                requireNoAutoPublishLink(record);
                if (record.publishedImmediately()) {
                    throw new AuditRuleViolationException("AUD-04", "驳回不能标记为立即发布");
                }
            }
            case UNPUBLISH -> {
                requireStandard(record);
                requireReason(record.reason(), "AUD-01", "下架原因");
                requireAbsent(record.rejectCategory(), "AUD-02", "下架不写入驳回类别");
                requireAbsent(record.publishedAt(), "AUD-04", "下架不写入实际发布时间");
                requireAbsent(record.relatedSubmissionId(), "AUD-06", "下架不关联提交轮次");
                requireNoSchedule(record);
                requireNoAutoPublishLink(record);
                if (record.publishedImmediately()) {
                    throw new AuditRuleViolationException("AUD-04", "下架不能标记为立即发布");
                }
            }
            case AUTO_PUBLISH -> {
                requireSystemActor(record);
                if (record.publishedAt() == null) {
                    throw new AuditRuleViolationException("AUD-04",
                            "到期自动发布必须写入实际发布时间（SRS §6.6）");
                }
                if (record.relatedApprovalId() == null) {
                    throw new AuditRuleViolationException("AUD-07",
                            "到期自动发布必须关联审核通过留痕（SRS §6.6）");
                }
                Long approvalArticleId = auditLogMapper.selectApprovalArticleId(record.relatedApprovalId());
                if (approvalArticleId == null || approvalArticleId != record.articleId()) {
                    throw new AuditRuleViolationException("AUD-07",
                            "关联的审核通过留痕不属于该文章（SRS §6.6）");
                }
                requireAbsent(record.reviewStandardId(), "AUD-03", "到期自动发布不写入审核标准版本");
                requireAbsent(record.reason(), "AUD-01", "到期自动发布不写入原因或意见");
                requireAbsent(record.rejectCategory(), "AUD-02", "到期自动发布不写入驳回类别");
                requireAbsent(record.relatedSubmissionId(), "AUD-06", "到期自动发布不关联提交轮次");
                requireNoSchedule(record);
                if (record.publishedImmediately()) {
                    throw new AuditRuleViolationException("AUD-04", "到期自动发布不使用立即发布标记");
                }
            }
        }
    }

    /** BR-AUDIT-004：用户主体必须带账号 ID，系统主体必须不带。 */
    private void requireActor(AuditRecord record) {
        // 用户事件必须有账号 id，系统事件不能有账号 id。
        if (record.actorType() == null) {
            throw new AuditRuleViolationException("AUD-08", "留痕缺少操作人类型");
        }
        if (record.actorType() == ActorType.USER && record.actorId() == null) {
            throw new AuditRuleViolationException("AUD-08",
                    "用户留痕必须携带操作人账号 ID（BR-AUDIT-004）");
        }
        if (record.actorType() == ActorType.SYSTEM && record.actorId() != null) {
            throw new AuditRuleViolationException("AUD-08",
                    "系统留痕不得指向账号（BR-AUDIT-004）");
        }
    }

    /** 当前只有「到期自动发布」是系统事件；其它事件写到系统主体属于调用方用错工厂。 */
    private void requireSystemActor(AuditRecord record) {
        if (record.actorType() != ActorType.SYSTEM) {
            throw new AuditRuleViolationException("AUD-07",
                    "到期自动发布的操作人必须是系统（BR-AUDIT-004）");
        }
    }

    /** 审核通过 / 驳回 / 下架必须记录当时的审核标准版本（BR-AUDIT-005）。 */
    private void requireStandard(AuditRecord record) {
        if (record.reviewStandardId() == null) {
            throw new AuditRuleViolationException("AUD-03",
                    "审核通过 / 驳回 / 下架必须记录审核标准版本（BR-AUDIT-005）");
        }
    }

    /** 提交 / 撤回 / 改期 / 到期自动发布不写入审核结论类字段。 */
    private void requireNoReviewConclusion(AuditRecord record) {
        requireAbsent(record.reviewStandardId(), "AUD-03", "该事件不写入审核标准版本");
        requireAbsent(record.reason(), "AUD-01", "该事件不写入原因或意见");
        requireAbsent(record.rejectCategory(), "AUD-02", "该事件不写入驳回类别");
        requireAbsent(record.publishedAt(), "AUD-04", "该事件不写入实际发布时间");
        requireAbsent(record.relatedSubmissionId(), "AUD-06", "该事件不关联提交轮次");
    }

    private void requireNoSchedule(AuditRecord record) {
        if (record.scheduleFrom() != null || record.scheduleTo() != null) {
            throw new AuditRuleViolationException("AUD-05", "只有改期事件写入预定时间变更");
        }
    }

    private void requireNoAutoPublishLink(AuditRecord record) {
        if (record.relatedApprovalId() != null) {
            throw new AuditRuleViolationException("AUD-07", "只有到期自动发布关联审核通过留痕");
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
        // 审核通过/驳回必须关联同一篇文章的这一轮提交，防止旧页面审新内容。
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
     * <p>「立即发布」由 {@link AuditRecord#approvePublished} / {@link AuditRecord#approveScheduled}
     * 显式表达，不靠 {@code publishedAt} 是否为空反推——否则调用方漏传时只会静默入库。
     */
    private void requireApprovePublishTime(AuditRecord record) {
        // 立即发布必须有发布时间；进待发布不能带发布时间。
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

    private void requireRejectCategory(String category) {
        if (category == null || category.isBlank()) {
            throw new AuditRuleViolationException("AUD-02",
                    "驳回必须记录驳回类别（BR-CONTENT-005）");
        }
        if (category.length() > REJECT_CATEGORY_MAX_LENGTH) {
            throw new AuditRuleViolationException("AUD-02",
                    "驳回类别超过 " + REJECT_CATEGORY_MAX_LENGTH + " 字符");
        }
    }

    private void requireAbsent(Object value, String ruleCode, String message) {
        if (value != null) {
            throw new AuditRuleViolationException(ruleCode, message + "（SRS §6.6 字段规则）");
        }
    }
}
