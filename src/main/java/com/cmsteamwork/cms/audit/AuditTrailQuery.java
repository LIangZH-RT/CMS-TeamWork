package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.audit.mapper.AuditLogMapper;
import org.springframework.stereotype.Service;

/**
 * 留痕只读查询（<b>归属 H</b>）。
 *
 * <p>审核流需要「当前提交轮次」来执行 SRS §5.6 的轮次保护：
 * 审核通过 / 驳回必须绑定管理员实际查看的那一轮提交，旧页面的请求不得审核新一轮内容。
 * 轮次标识就是本轮「提交审核」留痕的 ID（team-division.md §1.2），因此这里是只读查询，
 * 不引入新表、也不把轮次冗余存回文章（SRS §7.2）。
 *
 * <p>H 的完整查询（#19 留痕列表、最近驳回 / 下架窗口函数）合入后，本类可并入或删除；
 * 对审核流而言入口保持不变，避免调用方跟着改。
 */
@Service
public class AuditTrailQuery {

    private final AuditLogMapper auditLogMapper;

    public AuditTrailQuery(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    /** 当前提交轮次 ID；从未提交过返回 {@code null}。 */
    public Long currentSubmissionId(long articleId) {
        return auditLogMapper.selectCurrentSubmissionId(articleId);
    }
}
