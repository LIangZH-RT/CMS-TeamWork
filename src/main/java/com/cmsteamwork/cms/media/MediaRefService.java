package com.cmsteamwork.cms.media;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.MediaUsage;
import com.cmsteamwork.cms.media.entity.MediaFile;
import com.cmsteamwork.cms.media.entity.MediaFormat;
import com.cmsteamwork.cms.media.mapper.MediaFileMapper;
import com.cmsteamwork.cms.media.mapper.MediaFormatMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 媒体引用关系维护（E 对外提供给 C 调用）。
 *
 * <p>归属与表的边界见 {@code architecture.md} §5.3（归属隔离的落地）与
 * {@code team-division.md} §1.3「表所有权规则」
 * （{@code media_file} / {@code media_purge_job} 由 E 写，{@code article} 由 C 写）。
 * C 写文章时，媒体行的引用变更必须走本服务，不能直写 media_file。
 *
 * <p>职责：
 * <ul>
 *   <li>{@link #syncReferences}：文章保存正文 / 封面 / 音频时，校验引用合法、标记 {@code linked_at}、
 *       删除被移除 / 替换的媒体行（物理文件在事务提交后删，见 {@link MediaFileCleaner}）；</li>
 *   <li>{@link #deleteAllForArticle}：文章逻辑删除时，清掉其全部媒体行（含未关联孤儿，BR-DEL-004）；</li>
 *   <li>{@link #requireOwned}：校验单个媒体属于某文章且用途正确，供 C 在保存前单独判定。</li>
 * </ul>
 *
 * <p>所有方法都在调用方（C）的事务内执行：抛异常会回滚 C 的文章保存，保证“引用关系变更与内容保存共同成功”。
 */
@Service
public class MediaRefService {

    private final MediaFileMapper mediaFileMapper;
    private final MediaFormatMapper mediaFormatMapper;
    private final MediaFileCleaner mediaFileCleaner;
    private final Clock clock;

    public MediaRefService(MediaFileMapper mediaFileMapper,
                           MediaFormatMapper mediaFormatMapper,
                           MediaFileCleaner mediaFileCleaner,
                           Clock clock) {
        this.mediaFileMapper = mediaFileMapper;
        this.mediaFormatMapper = mediaFormatMapper;
        this.mediaFileCleaner = mediaFileCleaner;
        this.clock = clock;
    }

    /**
     * 同步某篇文章的媒体引用。
     *
     * <p><b>{@code inlineMediaIds} 是必填参数</b>：要清空正文内联图片请传 {@code List.of()}（空集合），
     * 传 {@code null} 抛 {@code 40000 PARAM_INVALID}。之所以不接受 null，是因为 null 在旧语义下
     * 「什么都不做」，而 C 想表达「清空」时极易误传 null，结果是被移除的内联图既不删行、也不落
     * 24h 清理（linked_at 非空），成为永久泄漏的失效引用。
     *
     * <p><b>给 C 的调用约定（2026-12-02 收紧）</b>：此前 {@code null} 被当作「不处理内联图」静默接受；
     * 现在 {@code null} 是调用方错误，一律 40000。C 保存正文时必须显式传「解析正文得到的完整 id 集合」，
     * 清空则传 {@code List.of()}。这是跨模块行为变更，C 接入 #9 / #42 时按此实现。
     *
     * @param articleId      文章 id
     * @param coverMediaId   封面媒体 id，可为 null（无封面）
     * @param audioMediaId   音频媒体 id，可为 null（无音频）
     * @param inlineMediaIds 正文内联图片 id 集合，必填（可为空集合；元素不可为 null）
     */
    @Transactional
    public void syncReferences(long articleId, Long coverMediaId, Long audioMediaId, Collection<Long> inlineMediaIds) {
        // 必填：清空请传 List.of()。null 在旧语义下是「什么都不做」，C 想表达「清空」时极易误传，
        // 结果被移除的内联图既不删行也不落 24h 清理（linked_at 非空），成为永久泄漏的失效引用。
        // 用显式判断而不是 Objects.requireNonNull：后者抛 NPE，会被全局兜底 handler 转成 500，
        // 契约要求的是 40000 PARAM_INVALID（api-spec §3.3 通用参数错误码）。
        if (inlineMediaIds == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Set<Long> referenced = new HashSet<>();

        // 1. 校验每一处引用：存在、属于本文、用途正确
        if (coverMediaId != null) {
            requireOwned(coverMediaId, articleId, MediaUsage.COVER);
            referenced.add(coverMediaId);
        }
        if (audioMediaId != null) {
            requireOwned(audioMediaId, articleId, MediaUsage.AUDIO);
            referenced.add(audioMediaId);
        }
        for (Long id : inlineMediaIds) {
            if (id == null) {
                throw new ApiException(ErrorCode.MEDIA_REFERENCE_INVALID);
            }
            requireOwned(id, articleId, MediaUsage.INLINE_IMAGE);
            referenced.add(id);
        }

        // 2. 标记为已关联（仅 linked_at 仍为 NULL 的行）；并发清理可能删掉某行，这里再复查一次
        if (!referenced.isEmpty()) {
            mediaFileMapper.markLinked(referenced, now);
            for (Long id : referenced) {
                if (mediaFileMapper.selectById(id) == null) {
                    throw new ApiException(ErrorCode.MEDIA_REFERENCE_INVALID);
                }
            }
        }

        // 3. 删除“曾被引用但已不在新引用集合里”的行（孤儿 linked_at NULL 的不动，留给 24h 任务）
        List<MediaFile> previouslyLinked = mediaFileMapper.selectList(
                new LambdaQueryWrapper<MediaFile>()
                        .eq(MediaFile::getArticleId, articleId)
                        .isNotNull(MediaFile::getLinkedAt));
        List<Long> removedIds = new ArrayList<>();
        for (MediaFile row : previouslyLinked) {
            if (!referenced.contains(row.getId())) {
                removedIds.add(row.getId());
            }
        }
        if (!removedIds.isEmpty()) {
            List<MediaFile> removedRows = mediaFileMapper.selectBatchIds(removedIds);
            mediaFileMapper.deleteBatchIds(removedIds);
            mediaFileCleaner.deleteAfterCommit(toRelativePaths(removedRows));
        }
    }

    /** 文章逻辑删除时清理其全部媒体行（含未关联孤儿），物理文件在事务提交后删。 */
    @Transactional
    public void deleteAllForArticle(long articleId) {
        List<MediaFile> rows = mediaFileMapper.selectList(
                new LambdaQueryWrapper<MediaFile>().eq(MediaFile::getArticleId, articleId));
        if (rows.isEmpty()) {
            return;
        }
        List<String> paths = toRelativePaths(rows);
        mediaFileMapper.deleteAllByArticleId(articleId);
        mediaFileCleaner.deleteAfterCommit(paths);
    }

    /** 校验媒体存在、属于 articleId、用途为 expectedUsage，否则抛 400 MEDIA_REFERENCE_INVALID。 */
    public MediaFile requireOwned(long mediaId, long articleId, MediaUsage expectedUsage) {
        MediaFile row = mediaFileMapper.selectById(mediaId);
        if (row == null
                || row.getArticleId() == null
                || row.getArticleId() != articleId
                || row.getMediaUsage() != expectedUsage) {
            throw new ApiException(ErrorCode.MEDIA_REFERENCE_INVALID);
        }
        return row;
    }

    private List<String> toRelativePaths(List<MediaFile> rows) {
        if (rows.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> formatCodes = rows.stream().map(MediaFile::getFormatCode).collect(Collectors.toSet());
        Map<String, MediaFormat> formatByCode = mediaFormatMapper.selectBatchIds(formatCodes).stream()
                .collect(Collectors.toMap(MediaFormat::getCode, Function.identity()));
        List<String> paths = new ArrayList<>(rows.size());
        for (MediaFile row : rows) {
            MediaFormat fmt = formatByCode.get(row.getFormatCode());
            String ext = fmt != null ? fmt.getExtension() : "bin";
            paths.add(MediaPaths.relativePath(row.getMediaUsage(), row.getStorageKey(), ext));
        }
        return paths;
    }
}
