package com.cmsteamwork.cms.article.review;

import com.cmsteamwork.cms.article.review.entity.ReviewStandardEntity;
import com.cmsteamwork.cms.article.review.mapper.ReviewStandardMapper;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 审核标准版本的读服务（<b>归属 D</b>，表 {@code review_standard}，SRS §6.1.1、决策 Q10）。
 *
 * <p>「当前版本 = 已生效的最新一行」。审核通过 / 驳回 / 下架的留痕必须记录<b>当时</b>的版本
 * （BR-AUDIT-005），因此写入前在这里取一次，而不是让客户端传（api-spec §7.2）。
 *
 * <p>时间取注入的 UTC {@link Clock}，与 {@code effective_from}（UTC）同口径；
 * 测试可换 {@link Clock#fixed}，不必改业务代码（team-division.md §3.7）。
 */
@Service
public class ReviewStandardService {

    private final ReviewStandardMapper reviewStandardMapper;
    private final Clock clock;

    public ReviewStandardService(ReviewStandardMapper reviewStandardMapper, Clock clock) {
        this.reviewStandardMapper = reviewStandardMapper;
        this.clock = clock;
    }

    /**
     * 当前生效的审核标准。
     *
     * @throws IllegalStateException 字典没有可用行——这是迁移数据缺失，属于部署错误，
     *                               不能变成 404 或 400 让调用方猜
     */
    public ReviewStandardEntity current() {
        ReviewStandardEntity standard = reviewStandardMapper.selectCurrent(LocalDateTime.now(clock));
        if (standard == null) {
            throw new IllegalStateException("review_standard 没有已生效的版本，检查 V8 迁移是否执行");
        }
        return standard;
    }

    /** 当前审核标准的主键，直接写入 {@code audit_log.review_standard_id}。 */
    public int currentId() {
        return current().getId();
    }
}
