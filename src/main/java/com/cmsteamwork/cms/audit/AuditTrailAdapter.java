package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.article.review.port.AuditTrailGateway;
import com.cmsteamwork.cms.article.review.port.ReviewAuditEvent;
import com.cmsteamwork.cms.common.AuditRuleViolationException;
import com.cmsteamwork.cms.common.enums.ActorType;
import com.cmsteamwork.cms.common.enums.AuditAction;
import org.springframework.stereotype.Component;

/**
 * {@code AuditTrailGateway} 的适配（<b>端口由 D 声明，本实现归属 H</b>）。
 *
 * <p>审核流的端口类型只有 {@code String} 形式的动作代码，而留痕的实体与枚举归 H。
 * 这个类就是两者之间唯一的一层翻译，避免 D 的包与 H 的枚举互相依赖：
 * <ul>
 *   <li>{@link ReviewAuditEvent#action()}（{@code APPROVE} / {@code REJECT} / {@code UNPUBLISH}）
 *       → {@link AuditAction}；</li>
 *   <li>{@link ReviewAuditEvent} → {@link AuditRecord}，其余字段同名直传。</li>
 * </ul>
 *
 * <p>事务语义不在这里：{@link AuditWriter#append} 依赖调用方（审核 Service）已经在事务中
 * （FR-AUDIT-001、SRS §5.6）。本类也不做任何校验——AUD-01～08 由 {@code AuditWriter} 统一判。
 *
 * <p><b>TEAM-ACK（2026-12-05，H 已认领）</b>：本类原随 {@code audit/} 由 D 在 #21 补上，
 * 用来在 H 的实现合入前保持 Spring 上下文可装配。H 已认领 {@code audit/}，
 * 审核流入口保持不变，避免已合入的审核动作跟着改。
 * 类注释里引用 D 的端口是<b>依赖方向</b>的体现（H 的包实现 D 声明的端口），
 * 与 module-boundaries §3 第 7 条「{@code common/} 不得依赖业务包」不冲突——本类在 {@code audit/}，
 * 而 {@code audit/} 本来就按「所有者实现我的端口」被 D 依赖。
 */
@Component
public class AuditTrailAdapter implements AuditTrailGateway {

    private final AuditWriter auditWriter;
    private final AuditTrailQuery auditTrailQuery;

    public AuditTrailAdapter(AuditWriter auditWriter, AuditTrailQuery auditTrailQuery) {
        this.auditWriter = auditWriter;
        this.auditTrailQuery = auditTrailQuery;
    }

    @Override
    public void append(ReviewAuditEvent event) {
        auditWriter.append(toRecord(event));
    }

    @Override
    public Long currentSubmissionId(long articleId) {
        return auditTrailQuery.currentSubmissionId(articleId);
    }

    private static AuditRecord toRecord(ReviewAuditEvent event) {
        AuditAction action = toAction(event.action());
        return new AuditRecord(action,
                event.articleId(),
                ActorType.USER,
                event.actorId(),
                event.reviewStandardId(),
                event.reason(),
                event.rejectCategory(),
                event.publishedAt(),
                // 审核流不涉及改期与到期发布：scheduleFrom/scheduleTo/relatedApprovalId 保持 null
                null,
                null,
                null,
                event.relatedSubmissionId(),
                event.publishedImmediately());
    }

    /**
     * 端口字符串 → 枚举。审核流只会写这三类，其余属于别的流程（提交 / 撤回 / 改期 / 到期发布），
     * 走到这里说明调用方用错了端口——按代码缺陷处理，交给 {@code AuditWriter#validate} 的 500 路径。
     */
    private static AuditAction toAction(String actionCode) {
        if (actionCode == null) {
            throw new AuditRuleViolationException("AUD-08", "留痕缺少操作类型");
        }
        try {
            return AuditAction.valueOf(actionCode);
        } catch (IllegalArgumentException ex) {
            throw new AuditRuleViolationException("AUD-08", "未知的留痕操作类型：" + actionCode);
        }
    }
}
