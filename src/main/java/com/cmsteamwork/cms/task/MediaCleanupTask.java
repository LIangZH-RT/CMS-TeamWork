package com.cmsteamwork.cms.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cmsteamwork.cms.media.MediaFileCleaner;
import com.cmsteamwork.cms.media.MediaPaths;
import com.cmsteamwork.cms.media.MediaUsage;
import com.cmsteamwork.cms.media.entity.MediaFile;
import com.cmsteamwork.cms.media.entity.MediaFormat;
import com.cmsteamwork.cms.media.mapper.MediaFileMapper;
import com.cmsteamwork.cms.media.mapper.MediaFormatMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 媒体清理任务（FR-MEDIA-003，BR-MEDIA-004 / BR-DEL-004，architecture §6.2）：
 * <ol>
 *   <li>清理“上传成功但从未关联、满 24 小时”的孤儿文件；</li>
 *   <li>重试 {@code media_purge_job} 里删除失败的物理文件（按指数退避）。</li>
 * </ol>
 *
 * <p>孤儿清理前会<b>再次确认仍未关联</b>（{@code deleteUnlinkedIfStillNull} 带 {@code linked_at IS NULL} 条件 + 行锁），
 * 与“保存引用”竞争时谁先拿到行谁赢，不会误删刚关联上的有效文件（BR-MEDIA-004）。
 */
@Component
public class MediaCleanupTask {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupTask.class);

    /** 上传后未关联的保留时长：24 小时。 */
    private static final long ORPHAN_RETENTION_HOURS = 24L;

    /**
     * 单批处理条数。查询必须有上限：孤儿总量不受控，一次 {@code selectList} 全取会让单轮耗时
     * 随积压线性增长，最坏延迟（{@code 20s + 单轮}）就没有界，BR-MEDIA-004 的「60 秒内」随之落空。
     */
    private static final int ORPHAN_BATCH = 200;

    private final MediaFileMapper mediaFileMapper;
    private final MediaFormatMapper mediaFormatMapper;
    private final MediaFileCleaner mediaFileCleaner;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public MediaCleanupTask(MediaFileMapper mediaFileMapper,
                            MediaFormatMapper mediaFormatMapper,
                            MediaFileCleaner mediaFileCleaner,
                            PlatformTransactionManager transactionManager,
                            Clock clock) {
        this.mediaFileMapper = mediaFileMapper;
        this.mediaFormatMapper = mediaFormatMapper;
        this.mediaFileCleaner = mediaFileCleaner;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 每 {@code cms.media.cleanup-interval}（默认 20s）跑一次，满足 BR-MEDIA-004「满 24 小时后 60 秒内完成清理」。
     *
     * <p>间隔必须是 20s 而非 60s：孤儿在 {@code created_at + 24h} 时刻才「到期」，而清理只在每批开始时
     * 取一次 {@code now}。用 {@code fixedDelay}（上一批结束后再等一个间隔）时，最坏延迟 =
     * 轮询间隔 + 单批执行时间；取 60s 时最坏延迟必然超过 60s（固定误差已用满），取 20s 才有
     * ≤ 20s + 单批的余量，单批耗时需 < 40s（单批上限 {@value #ORPHAN_BATCH} 条，常规值远低于此）。
     *
     * <p>用专用调度器 {@code mediaTaskScheduler}：默认调度器是单线程，
     * {@code AutoPublishTask}（{@code application.properties} 中 15s 一轮）会把清理轮次排到后面。
     */
    @Scheduled(fixedDelayString = "${cms.media.cleanup-interval:20000}", scheduler = "mediaTaskScheduler")
    public void cleanup() {
        int orphans = cleanupUnlinkedOrphans();
        int retried = mediaFileCleaner.retryDueJobs(LocalDateTime.now(clock));
        if (orphans > 0 || retried > 0) {
            log.info("媒体清理：删除孤儿 {} 个，重试失败任务 {} 个", orphans, retried);
        }
    }

    /** 按批清理孤儿；一批删满说明可能还有积压，继续下一批，但每批都有界。 */
    private int cleanupUnlinkedOrphans() {
        int deleted = 0;
        int batch;
        do {
            batch = cleanupOneBatch();
            deleted += batch;
        } while (batch >= ORPHAN_BATCH);
        return deleted;
    }

    private int cleanupOneBatch() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusHours(ORPHAN_RETENTION_HOURS);
        List<MediaFile> orphans = mediaFileMapper.selectList(
                new LambdaQueryWrapper<MediaFile>()
                        .isNull(MediaFile::getLinkedAt)
                        .le(MediaFile::getCreatedAt, cutoff)
                        .orderByAsc(MediaFile::getCreatedAt)
                        .last("LIMIT " + ORPHAN_BATCH));
        if (orphans.isEmpty()) {
            return 0;
        }
        Map<String, MediaFormat> fmtByCode = loadFormats(orphans);
        int deleted = 0;
        for (MediaFile row : orphans) {
            // 每条独立事务：删除时再校验 linked_at 仍为 NULL，防与引用保存竞争
            Boolean removed = transactionTemplate.execute(status ->
                    mediaFileMapper.deleteUnlinkedIfStillNull(row.getId()) > 0);
            if (Boolean.TRUE.equals(removed)) {
                deleted++;
                MediaFormat fmt = fmtByCode.get(row.getFormatCode());
                String ext = fmt != null ? fmt.getExtension() : "bin";
                String path = MediaPaths.relativePath(row.getMediaUsage(), row.getStorageKey(), ext);
                // 事务已提交，此处无活动事务 → 立即删文件；失败进 media_purge_job 重试
                mediaFileCleaner.deleteAfterCommit(List.of(path));
            }
        }
        return deleted;
    }

    private Map<String, MediaFormat> loadFormats(List<MediaFile> rows) {
        Set<String> codes = rows.stream().map(MediaFile::getFormatCode).collect(Collectors.toSet());
        return mediaFormatMapper.selectBatchIds(codes).stream()
                .collect(Collectors.toMap(MediaFormat::getCode, Function.identity()));
    }
}
