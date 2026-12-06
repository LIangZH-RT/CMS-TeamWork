package com.cmsteamwork.cms.article.flow;

import com.cmsteamwork.cms.article.ArticleRepository;
import com.cmsteamwork.cms.article.content.MarkdownContentValidator;
import com.cmsteamwork.cms.article.dto.ArticleFlowResult;
import com.cmsteamwork.cms.article.enums.ArticleAction;
import com.cmsteamwork.cms.article.query.ArticleRow;
import com.cmsteamwork.cms.audit.AuditRecord;
import com.cmsteamwork.cms.audit.AuditWriter;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.ArticleStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * 编辑侧状态机（<b>归属 G</b>：#11 提交、#12 撤回、#13 改期，SRS §5.2 路径 1～5）。
 *
 * <p>三个方法是一次完整的流程动作：<b>状态迁移、预定时间变化、留痕共同成功</b>
 * （与 {@code ReviewActionService} 的事务边界一致，FR-AUDIT-001）。
 * 由 {@code @Transactional} 保证，任一步失败整体回滚。
 *
 * <p>固定的判定顺序（api-spec §2.3，审核流与编辑流统一）：
 * <ol>
 *   <li><b>归属 / 存在性</b>：{@code SELECT ... FOR UPDATE} 取不到 → 404；
 *   <li><b>请求格式</b>：改期时间必须在未来 → 400；</li>
 *   <li><b>状态闸</b> → 409；</li>
 *   <li><b>业务前置</b>（提交正文必填、撤回预定时间未到）→ 400；</li>
 *   <li>写状态 + 写留痕。</li>
 * </ol>
 *
 * <p><b>为什么也要行锁</b>：审核流需要防住两名管理员同时审核同一篇（SRS §5.6），
 * 编辑流的 submit 同样需要防住"用户同时点两次提交"——虽然 {@code transitionStatus} 的
 * {@code WHERE status = from} 已经能挡住第二次，但在锁外做正文校验可能让"一次失败、一次成功"
 * 的两次请求共享同一份校验结果。用锁锁住 article 行后，校验和迁移都在锁内完成。
 *
 * <p>本类<b>不判权限</b>（切面判，404），但<b>判归属</b>（author_id ≠ actor_id → 404，
 * 不泄露「这篇文章存在但不是你的」）。
 *
 * <p>状态迁移走 {@code ArticleRepository#transitionStatus}（INV-01），
 * 留痕走 {@link AuditWriter}（H 的包）。端口没有中间层——G 直接调已注入的 Bean。
 * 这是因为审核流有跨包依赖（D 的 Service 不能直接依赖 H 的 AuditWriter），
 * 而 G 的状态机本来就在同一个 project-module 内，不需要额外端口。
 *
 * <p>归属检查：team-division.md §3.5 第 11 条，G 的状态机与 flow/port 归属 G。
 */
@Service
public class ArticleStateMachine {

    /** 允许提交的起点状态（SRS §5.2 路径 1～3）。 */
    private static final Set<String> SUBMIT_ALLOWED_FROM = Set.of(
            ArticleStatus.DRAFT.code(),
            ArticleStatus.REJECTED.code(),
            ArticleStatus.UNPUBLISHED.code());

    private final ArticleRepository articleRepository;
    private final MarkdownContentValidator markdownValidator;
    private final AuditWriter auditWriter;
    private final Clock clock;

    public ArticleStateMachine(ArticleRepository articleRepository,
                               MarkdownContentValidator markdownValidator,
                               AuditWriter auditWriter,
                               Clock clock) {
        this.articleRepository = articleRepository;
        this.markdownValidator = markdownValidator;
        this.auditWriter = auditWriter;
        this.clock = clock;
    }

    // ============================================================================
    //  三条迁移路径
    // ============================================================================

    /**
     * #11 提交审核（SRS §5.2 路径 1～3：DRAFT / REJECTED / UNPUBLISHED → PENDING_REVIEW）。
     *
     * <p>提交前必须满足：标题、正文、分类 ID 都不为空（FR-EDIT-004），
     * 正文 Markdown 规则校验通过（FR-MEDIA-004、api-spec §6.0）。
     * 两个校验任一不满足 → 400，不迁移、不留痕。
     *
     * @param articleId 文章 ID
     * @param actorId   当前操作人（必须是文章作者，归属闸）
     */
    @Transactional
    public ArticleFlowResult submit(long articleId, long actorId) {
        ArticleRow article = lockOwnedArticle(articleId, actorId);

        requireStatusIn(article.getStatus(), SUBMIT_ALLOWED_FROM);
        requireContentReady(article);

        boolean applied = articleRepository.transitionStatus(
                articleId, ArticleStatus.valueOf(article.getStatus()), ArticleStatus.PENDING_REVIEW,
                null, false, null) > 0;
        requireApplied(applied);

        auditWriter.append(AuditRecord.submit(articleId, actorId));
        return ArticleFlowResult.success(articleId, ArticleStatus.PENDING_REVIEW, ArticleAction.SUBMIT);
    }

    /**
     * #12 撤回（SRS §5.2 路径 4：SCHEDULED → DRAFT，清空预定时间）。
     *
     * <p>撤回<b>不</b>要求预定时间尚未到达：SRS BR-PUB-009 与 FR-SUBMIT-002 ④ 明确
     * 「预定时间已到达但尚未实际发布的文章也可以撤回」。与到期发布任务的竞态由两件事兜住——
     * 锁内重读的状态仍是 SCHEDULED，以及 {@code transitionStatus} 的
     * {@code status = 'SCHEDULED'} 条件；发布已成功则状态已变，这里得到 409。
     * 曾经加过「预定时间未到达」的前置校验，那是把并发保护误写成了业务规则。
     *
     * @param articleId 文章 ID
     * @param actorId   当前操作人（必须是文章作者）
     */
    @Transactional
    public ArticleFlowResult withdraw(long articleId, long actorId) {
        ArticleRow article = lockOwnedArticle(articleId, actorId);

        requireStatus(article.getStatus(), ArticleStatus.SCHEDULED.code());

        boolean applied = articleRepository.transitionStatus(
                articleId, ArticleStatus.SCHEDULED, ArticleStatus.DRAFT,
                null, true, null) > 0;
        requireApplied(applied);

        auditWriter.append(AuditRecord.withdraw(articleId, actorId));
        return ArticleFlowResult.success(articleId, ArticleStatus.DRAFT, ArticleAction.WITHDRAW);
    }

    /**
     * #13 改期（SRS §5.2 路径 5：SCHEDULED → SCHEDULED，更新预定时间）。
     *
     * <p>新时间必须晚于当前时刻（BR-SCHEDULE-001、api-spec §2.4）。
     * 状态保持 SCHEDULED，只更新 {@code scheduled_publish_time} 列。
     * 留痕记录变更前后两个时间，便于审计追查（SRS §6.6 schedule_change）。
     *
     * @param articleId 文章 ID
     * @param actorId   当前操作人（必须是文章作者）
     * @param newTime   新的预定发布时间（必须在未来）
     */
    @Transactional
    public ArticleFlowResult reschedule(long articleId, long actorId, LocalDateTime newTime) {
        ArticleRow article = lockOwnedArticle(articleId, actorId);
        LocalDateTime oldTime = article.getScheduledPublishTime();

        requireStatus(article.getStatus(), ArticleStatus.SCHEDULED.code());
        requireScheduledNotYetReached(article);
        requireFuture(newTime, "预定发布时间必须晚于当前时间");

        boolean applied = articleRepository.transitionStatus(
                articleId, ArticleStatus.SCHEDULED, ArticleStatus.SCHEDULED,
                newTime, false, null) > 0;
        requireApplied(applied);

        auditWriter.append(AuditRecord.reschedule(articleId, actorId, oldTime, newTime));
        return ArticleFlowResult.success(articleId, ArticleStatus.SCHEDULED, ArticleAction.RESCHEDULE);
    }

    // ============================================================================
    //  公共校验（锁内）
    // ============================================================================

    /** 锁行 + 归属校验；不存在或不是自己的 → 404（INV-09 不泄露归属）。 */
    private ArticleRow lockOwnedArticle(long articleId, long actorId) {
        ArticleRow article = articleRepository.selectForUpdate(articleId);
        if (article == null || article.getAuthorId() == null || article.getAuthorId() != actorId) {
            throw ApiException.notFound();
        }
        return article;
    }

    /** 当前状态必须等于指定值；否则 409 STATE_CONFLICT。 */
    private void requireStatus(String actual, String expected) {
        if (!expected.equals(actual)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
    }

    /** 当前状态必须在给定集合内；否则 409 STATE_CONFLICT。 */
    private void requireStatusIn(String actual, Set<String> allowed) {
        if (!allowed.contains(actual)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
    }

    /**
     * 正文校验：标题、正文、分类 ID 非空 + Markdown 规则校验通过。
     *
     * <p>Markdown 校验在编辑保存时已经做过一次，提交再做一次是为了防住"保存后、
     * 提交前有人通过直接改库绕过校验"的极端情况——校验代价很低，双保险更安全。
     */
    private void requireContentReady(ArticleRow article) {
        if (article.getTitle() == null || article.getTitle().isBlank()) {
            throw new ApiException(ErrorCode.ARTICLE_INCOMPLETE);
        }
        if (article.getContent() == null || article.getContent().isBlank()) {
            throw new ApiException(ErrorCode.ARTICLE_INCOMPLETE);
        }
        if (article.getCategoryId() == null) {
            throw new ApiException(ErrorCode.ARTICLE_INCOMPLETE);
        }
        var result = markdownValidator.validate(article.getContent());
        if (!result.violations().isEmpty()) {
            String firstViolation = result.violations().get(0).reason();
            throw new ApiException(ErrorCode.CONTENT_REJECTED, firstViolation);
        }
    }

    /** 改期时间必须晚于当前（BR-SCHEDULE-001）。 */
    private void requireFuture(LocalDateTime time, String message) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (time == null || !time.isAfter(now)) {
            throw new ApiException(ErrorCode.SCHEDULE_TIME_INVALID, message);
        }
    }

    /** 预定时间还没到才能撤回——到达后文章自动发布（E 的定时任务），与撤回冲突。 */
    /** 改期专用：原预定时间已到达（但尚未发布）→ {@code 409 SCHEDULE_ALREADY_DUE}（api-spec §6.8、BR-PUB-008）。 */
    private void requireScheduledNotYetReached(ArticleRow article) {
        LocalDateTime scheduled = article.getScheduledPublishTime();
        if (scheduled == null || !scheduled.isAfter(LocalDateTime.now(clock))) {
            throw new ApiException(ErrorCode.SCHEDULE_ALREADY_DUE);
        }
    }

    /**
     * 迁移失败说明状态在锁外被并发改走（别人也提交/撤回了），按 SRS §5.6 返回 409。
     */
    private void requireApplied(boolean applied) {
        if (!applied) {
            throw new ApiException(ErrorCode.STATE_CONFLICT);
        }
    }
}
