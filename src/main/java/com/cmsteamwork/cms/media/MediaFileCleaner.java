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

import java.time.LocalDateTime;
import java.time.ZoneOffset;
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
 */
@Component
public class MediaFileCleaner {

    private static final Logger log = LoggerFactory.getLogger(MediaFileCleaner.class);
    private static final int MAX_ATTEMPTS = 6;

    private final StorageService storageService;
    private final MediaPurgeJobMapper purgeJobMapper;
    private final TransactionTemplate transactionTemplate;

    public MediaFileCleaner(StorageService storageService,
                            MediaPurgeJobMapper purgeJobMapper,
                            PlatformTransactionManager transactionManager) {
        this.storageService = storageService;
        this.purgeJobMapper = purgeJobMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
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
        job.setAttemptCount(nextAttempt);
        job.setLastError(error);
        job.setNextAttemptAt(backoff(now, nextAttempt));
        purgeJobMapper.updateById(job);
        if (nextAttempt >= MAX_ATTEMPTS) {
            log.error("媒体清理持续失败，已达 {} 次，请人工介入: {}", nextAttempt, job.getRelativePath());
        } else {
            log.warn("媒体清理重试失败 ({}): {}", nextAttempt, job.getRelativePath());
        }
    }

    /** 把一条失败路径写入重试表（幂等：相对路径唯一）；在独立事务里执行。 */
    public void recordPurgeJob(String relativePath, String error) {
        transactionTemplate.execute(status -> {
            MediaPurgeJob existing = purgeJobMapper.selectOne(
                    new LambdaQueryWrapper<MediaPurgeJob>()
                            .eq(MediaPurgeJob::getRelativePath, relativePath)
                            .last("LIMIT 1"));
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            if (existing == null) {
                MediaPurgeJob job = new MediaPurgeJob();
                job.setRelativePath(relativePath);
                job.setAttemptCount(1);
                job.setFirstFailedAt(now);
                job.setNextAttemptAt(backoff(now, 1));
                job.setLastError(truncate(error));
                purgeJobMapper.insert(job);
            } else {
                int next = (existing.getAttemptCount() == null ? 0 : existing.getAttemptCount()) + 1;
                existing.setAttemptCount(next);
                existing.setNextAttemptAt(backoff(now, next));
                existing.setLastError(truncate(error));
                purgeJobMapper.updateById(existing);
            }
            return null;
        });
    }

    /**
     * 指数退避，上限 1 小时（schema.md §6 步骤 4）。
     *
     * <p><b>永远返回非 null。</b>之前超过 {@link #MAX_ATTEMPTS} 返回 null，而
     * {@code media_purge_job.next_attempt_at} 是 {@code NOT NULL}（V7），MyBatis-Plus 的
     * {@code updateById} 默认跳过 null 字段，于是该行保持旧的过期时间、被扫描条件命中却
     * <b>永远轮不到别的行之外的进展</b>——重试事实上永久停摆，文件再也删不掉。
     * 现在改为封顶 1 小时持续重试，并把「已超过正常重试上限」作为告警条件暴露出来。
     */
    private LocalDateTime backoff(LocalDateTime now, int attempt) {
        return switch (attempt) {
            case 1 -> now.plusMinutes(5);
            case 2 -> now.plusMinutes(15);
            default -> now.plusHours(1);
        };
    }

    private String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > 500 ? s.substring(0, 500) : s;
    }
}
