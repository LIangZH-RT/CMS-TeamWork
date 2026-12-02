package com.cmsteamwork.cms.media;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.media.entity.MediaFile;
import com.cmsteamwork.cms.media.entity.MediaFormat;
import com.cmsteamwork.cms.media.enums.MediaUsage;
import com.cmsteamwork.cms.media.mapper.MediaFileMapper;
import com.cmsteamwork.cms.media.mapper.MediaFormatMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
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
 * 媒体引用关系维护（E 对外提供给 C 调用，architecture §3.5.1“只读联表、写走对方 Service”的反向：
 * C 写文章时，媒体行的引用变更必须走本服务，不能直写 media_file）。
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

    public MediaRefService(MediaFileMapper mediaFileMapper,
                           MediaFormatMapper mediaFormatMapper,
                           MediaFileCleaner mediaFileCleaner) {
        this.mediaFileMapper = mediaFileMapper;
        this.mediaFormatMapper = mediaFormatMapper;
        this.mediaFileCleaner = mediaFileCleaner;
    }

    /**
     * 同步某篇文章的媒体引用。
     *
     * <p><b>{@code inlineMediaIds} 必须传完整集合，不允许传 {@code null}。</b>本方法的语义是
     * 「这份集合就是文章当前的全部内联图引用」：不在集合里的已关联行会被删除。若允许 {@code null}
     * 表示「不改内联图」，调用方只改封面时传 null 就会被误读成「清空全部正文图」，且真的会删行删文件——
     * 这个歧义曾经存在，现在用必填 + 显式空集合消除：要清空就传 {@code List.of()}。
     *
     * @param articleId      文章 id
     * @param coverMediaId   封面媒体 id；{@code null} 表示无封面（会移除原封面）
     * @param audioMediaId   音频媒体 id；{@code null} 表示无音频（会移除原音频）
     * @param inlineMediaIds 正文内联图片 id 的<b>完整</b>集合；无内联图传 {@code List.of()}，不可传 {@code null}
     */
    @Transactional
    public void syncReferences(long articleId, Long coverMediaId, Long audioMediaId, Collection<Long> inlineMediaIds) {
        if (inlineMediaIds == null) {
            throw new IllegalArgumentException(
                    "inlineMediaIds 必须是完整集合（无内联图传 List.of()），不接受 null——"
                            + "null 会被误读为「清空全部正文图」并真的删除媒体行与文件");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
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
