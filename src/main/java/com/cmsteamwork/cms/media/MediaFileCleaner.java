package com.cmsteamwork.cms.media;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cmsteamwork.cms.media.entity.MediaPurgeJob;
import com.cmsteamwork.cms.media.mapper.MediaPurgeJobMapper;
import com.cmsteamwork.cms.media.storage.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 媒体物理文件清理（architecture §4.2 / §6.2，BR-MEDIA-004 / BR-DEL-004）。
 *
 * <p>两条铁律：
 * <ul>
 *   <li>删数据库行与删物理文件<b>解耦</b>：行在业务事务内删除，物理文件在事务提交后再删，
 *       业务绝不因文件删除失败而回滚（也不恢复已删行 / 已解引用）；</li>
 *   <li>文件删除失败 → 写一行 {@code media_purge_job}，由定时任务按指数退避重试。</li>
 * </ul>
 *
 * <p><b>重试永不停止</b>：{@code media_purge_job.next_attempt_at} 是 NOT NULL（V7）而 MP 默认
 * 跳过 null 字段，因此退避计算<b>必须始终返回非 null 时间</b>；到达 {@link #ERROR_LOG_THRESHOLD} 次后
 * 改为每 1 小时重试一次并升级为 error 日志，由人工/运维介入，而不是静默停摆。
 *
 * <p>「升级 error」是<b>单一出口</b>：无论失败来自首次记录（{@link #recordPurgeJob}）还是到期重试
 * （{@link #retryDueJobs}），都经过 {@link #applyFailure}，否则已耗尽阈值的路径再失败一次就会
 * 绕过 error 日志，又退回静默停摆。
 */
@Component
public class MediaFileCleaner {

    private static final Logger log = LoggerFactory.getLogger(MediaFileCleaner.class);

    /**
     * 达到该次数后日志升级为 error（任务本身继续每 1 小时重试）。
     *
     * <p>不是「最大重试次数」——重试永不停止，这个名字只描述日志级别切换的阈值。
     */
    private static final int ERROR_LOG_THRESHOLD = 6;

    /** 超过 {@link #ERROR_LOG_THRESHOLD} 之后的固定重试间隔。 */
    private static final long CAP_RETRY_HOURS = 1L;

    private final StorageService storageService;
    private final MediaPurgeJobMapper purgeJobMapper;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public MediaFileCleaner(StorageService storageService,
                            MediaPurgeJobMapper purgeJobMapper,
                            PlatformTransactionManager transactionManager,
                            Clock clock) {
        this.storageService = storageService;
        this.purgeJobMapper = purgeJobMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 在当前事务提交后删除这些文件；当前没有活动事务时立即删除。
     * 删除失败的路径会被记录到 {@code media_purge_job} 重试。
     */
    public void deleteAfterCommit(Collection<String> relativePaths) {
        if (relativePaths == null || relativePaths.isEmpty()) {
            return;
        }
        List<String> paths = List.copyOf(relativePaths);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    doDelete(paths);
                }
            });
        } else {
            doDelete(paths);
        }
    }

    private void doDelete(Collection<String> paths) {
        for (String path : paths) {
            if (!storageService.delete(path)) {
                recordPurgeJob(path, "delete failed");
            }
        }
    }

    /** 扫描到期（next_attempt_at <= now）的清理失败任务并重试；每条独立事务，互不影响。 */
    public int retryDueJobs(LocalDateTime now) {
        List<MediaPurgeJob> due = purgeJobMapper.selectList(
                new LambdaQueryWrapper<MediaPurgeJob>()
                        .isNotNull(MediaPurgeJob::getNextAttemptAt)
                        .le(MediaPurgeJob::getNextAttemptAt, now));
        int processed = 0;
        for (MediaPurgeJob job : due) {
            processed++;
            transactionTemplate.execute(status -> {
                retryOne(job, now);
                return null;
            });
        }
        return processed;
    }

    private void retryOne(MediaPurgeJob job, LocalDateTime now) {
        boolean ok;
        String error = null;
        try {
            ok = storageService.delete(job.getRelativePath());
            if (!ok && !storageService.exists(job.getRelativePath())) {
                // 文件已不存在（可能被手工清理），视为成功，删掉任务行
                ok = true;
            }
        } catch (RuntimeException e) {
            ok = false;
            error = truncate(e.toString());
        }
        if (ok) {
            purgeJobMapper.deleteById(job.getId());
            log.info("媒体清理重试成功: {}", job.getRelativePath());
            return;
        }
        int nextAttempt = (job.getAttemptCount() == null ? 0 : job.getAttemptCount()) + 1;
        applyFailure(job, now, nextAttempt, error);
        purgeJobMapper.updateById(job);
    }

    /** 把一条失败路径写入重试表（幂等：相对路径唯一）；在独立事务里执行。 */
    public void recordPurgeJob(String relativePath, String error) {
        transactionTemplate.execute(status -> {
            MediaPurgeJob existing = purgeJobMapper.selectOne(
                    new LambdaQueryWrapper<MediaPurgeJob>()
                            .eq(MediaPurgeJob::getRelativePath, relativePath)
                            .last("LIMIT 1"));
            LocalDateTime now = LocalDateTime.now(clock);
            if (existing == null) {
                MediaPurgeJob job = new MediaPurgeJob();
                job.setRelativePath(relativePath);
                job.setAttemptCount(1);
                job.setFirstFailedAt(now);
                job.setNextAttemptAt(backoff(now, 1));
                job.setLastError(truncate(error));
                purgeJobMapper.insert(job);
                log.warn("媒体清理失败，已记录重试 ({}): {}", 1, relativePath);
            } else {
                int next = (existing.getAttemptCount() == null ? 0 : existing.getAttemptCount()) + 1;
                applyFailure(existing, now, next, error);
                purgeJobMapper.updateById(existing);
            }
            return null;
        });
    }

    /**
     * 两条失败路径（首次记录 / 到期重试）共用的写回与日志出口。
     *
     * <p>只负责改内存对象，持久化由调用方完成——{@code recordPurgeJob} 与 {@code retryOne}
     * 处在不同的事务边界（各自独立事务），合并写库会打乱「每条互不影响」的语义。
     */
    private void applyFailure(MediaPurgeJob job, LocalDateTime now, int attempt, String error) {
        job.setAttemptCount(attempt);
        job.setLastError(error);
        job.setNextAttemptAt(backoff(now, attempt));
        if (attempt >= ERROR_LOG_THRESHOLD) {
            // 不再静默：任务仍在重试（每 1 小时），但已达阈值，需要人工介入排查
            log.error("媒体清理连续失败达 {} 次，转为每 {} 小时重试，请人工处理: path={} 首次失败={} 最近错误={}",
                    attempt, CAP_RETRY_HOURS, job.getRelativePath(), job.getFirstFailedAt(), job.getLastError());
        } else {
            log.warn("媒体清理重试失败 ({}): {}", attempt, job.getRelativePath());
        }
    }

    /**
     * 指数退避：1→5m, 2→15m, 3→1h, 4→6h, 5→24h, ≥6→1h（封顶后持续重试，不再放弃）。
     *
     * <p><b>永远返回非 null</b>：{@code media_purge_job.next_attempt_at} 是 NOT NULL，
     * 而 MyBatis-Plus {@code updateById} 默认跳过 null 字段，若这里返回 null，退避更新会被静默丢弃，
     * 任务在第 6 次失败后永久停摆、且没有任何日志提示。
     */
    private LocalDateTime backoff(LocalDateTime now, int attempt) {
        return switch (attempt) {
            case 1 -> now.plusMinutes(5);
            case 2 -> now.plusMinutes(15);
            case 3 -> now.plusHours(1);
            case 4 -> now.plusHours(6);
            case 5 -> now.plusHours(24);
            default -> now.plusHours(CAP_RETRY_HOURS);
        };
    }

    private String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > 500 ? s.substring(0, 500) : s;
    }
}
