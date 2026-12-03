package com.cmsteamwork.cms.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 到期自动发布任务（FR-PUBLISH-002，BR-PUB-004 / BR-PUB-007，architecture §6.1）。
 *
 * <p>职责边界刻意收窄：
 * <ul>
 *   <li>本类只扫描“哪些文章到期了”（只读 SELECT）；</li>
 *   <li>真正的状态迁移（article.status）与 AUTO_PUBLISH 留痕（audit_log）由 G 经
 *       {@link ScheduledPublishGateway} 完成，E 不直写这两张表（INV-01 / INV-04）。</li>
 * </ul>
 *
 * <p>每篇文章一个独立事务（在 G 的实现里 REQUIRES_NEW），单篇失败只记日志、不影响其他篇；
 * 服务恢复后下次扫描会补处理到期文章（BR-PUB-004）。
 */
@Component
public class AutoPublishTask {

    private static final Logger log = LoggerFactory.getLogger(AutoPublishTask.class);

    private final ArticleScheduleMapper articleScheduleMapper;
    private final ObjectProvider<ScheduledPublishGateway> gatewayProvider;
    private final Clock clock;

    public AutoPublishTask(ArticleScheduleMapper articleScheduleMapper,
                           ObjectProvider<ScheduledPublishGateway> gatewayProvider,
                           Clock clock) {
        this.articleScheduleMapper = articleScheduleMapper;
        this.gatewayProvider = gatewayProvider;
        this.clock = clock;
    }

    /**
     * 每 {@code cms.publish.scan-interval} 扫一次，满足“到期后 60 秒内上线”。
     * {@code application.properties} 把它覆盖为 15s（注解上的 30s 只是缺省值）。
     * 用 fixedDelay 而非 fixedRate：上一轮没跑完不会并发堆积。
     */
    @Scheduled(fixedDelayString = "${cms.publish.scan-interval:30000}")
    public void publishDue() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Long> due = articleScheduleMapper.selectDueScheduledIds(now);
        if (due.isEmpty()) {
            return;
        }
        ScheduledPublishGateway gateway = gatewayProvider.getIfAvailable();
        if (gateway == null) {
            // G 的状态机尚未合入：应用仍能启动，但到期发布暂不执行，记日志提醒
            log.warn("到期自动发布：ScheduledPublishGateway 未实现（G 未合入），本轮跳过 {} 篇到期文章", due.size());
            return;
        }
        for (long articleId : due) {
            try {
                gateway.publishDueArticle(articleId, now);
            } catch (Exception e) {
                log.error("到期自动发布失败 articleId={} : {}", articleId, e.toString());
            }
        }
    }
}
