package com.cmsteamwork.cms.article.review;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cmsteamwork.cms.common.dto.PageResult;
import com.cmsteamwork.cms.article.review.dto.ReviewAuthor;
import com.cmsteamwork.cms.article.review.dto.ReviewCategory;
import com.cmsteamwork.cms.article.review.dto.ReviewQueueItem;
import com.cmsteamwork.cms.article.review.dto.ReviewTag;
import com.cmsteamwork.cms.article.review.mapper.ReviewQueueMapper;
import com.cmsteamwork.cms.article.review.query.ReviewQueueRow;
import com.cmsteamwork.cms.article.review.query.ReviewTagRow;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 审核队列查询（<b>归属 D</b>，#14，api-spec §7.1、FR-REVIEW-001）。
 *
 * <p>三件事：
 * <ol>
 *   <li><b>只读</b>：管理员审核时看内容要完整（BR-CONTENT-001），但正文与媒体由 #8 详情提供，
 *       队列只给审核页需要的摘要字段；</li>
 *   <li><b>固定排序</b>：提交时间升序、同一提交时间按文章 ID 升序，先提交先审；不接受客户端排序；</li>
 *   <li><b>不做 N+1</b>：一页一次联表查询 + 一次批量标签查询；分页的 {@code total}
 *       与列表基于同一套筛选条件（BR-SEARCH-003）。</li>
 * </ol>
 *
 * <p>本服务不判权限：权限闸在 Controller 的 {@code @RequiresPermission("review:queue")}，
 * 编辑调用在切面层就得到 404（SRS §4.4、INV-09）。
 */
@Service
public class ReviewQueueService {

    /** api-spec §1.5：{@code page_size} 1～100。 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 状态与动作代码（api-spec §4.1）；共享枚举归 H 的 {@code common/enums}，尚未合入。 */
    private static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
    private static final String ACTION_SUBMIT = "SUBMIT";

    private final ReviewQueueMapper reviewQueueMapper;

    public ReviewQueueService(ReviewQueueMapper reviewQueueMapper) {
        this.reviewQueueMapper = reviewQueueMapper;
    }

    /**
     * 查询待审核队列。
     *
     * @param page      页码，从 1 开始
     * @param pageSize  每页条数 1～100
     * @param categoryId 可选分类筛选；一级分类包含其子分类（BR-SEARCH-008）
     * @param tagIds    可选标签筛选，多标签取交集（BR-SEARCH-005）
     * @param authorId  可选归属编辑筛选
     * @param keyword   可选关键字，匹配标题或摘要（BR-SEARCH-001）；不做正文检索
     */
    public PageResult<ReviewQueueItem> queue(int page, int pageSize, Long categoryId,
                                             List<Long> tagIds, Long authorId, String keyword) {
        validatePaging(page, pageSize);

        List<Long> distinctTagIds = distinctTagIds(tagIds);
        String keywordLike = escapeLike(keyword);

        IPage<ReviewQueueRow> result = reviewQueueMapper.selectQueue(
                new Page<>(page, pageSize),
                STATUS_PENDING_REVIEW,
                ACTION_SUBMIT,
                categoryId,
                distinctTagIds.isEmpty() ? null : distinctTagIds,
                distinctTagIds.size(),
                authorId,
                keywordLike);

        return new PageResult<>(toItems(result.getRecords()), page, pageSize, result.getTotal());
    }

    private void validatePaging(int page, int pageSize) {
        if (page < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID, ReviewInput.fieldError("page", "必须大于等于 1"));
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    ReviewInput.fieldError("page_size", "必须在 1 到 " + MAX_PAGE_SIZE + " 之间"));
        }
    }

    /** 去重并校验标签 ID；空集合表示不按标签筛选。 */
    private List<Long> distinctTagIds(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long tagId : tagIds) {
            if (tagId == null || tagId <= 0) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        ReviewInput.fieldError("tag_ids", "必须是正整数"));
            }
            distinct.add(tagId);
        }
        return new ArrayList<>(distinct);
    }

    /** 关键字去空白；空白视为不筛选。LIKE 通配符按 {@code ESCAPE '!'} 转义。 */
    private String escapeLike(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim()
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    /**
     * 组装一页的 DTO：标签先按文章分组，再与联表行合并。
     *
     * <p>这一页无论多少条，标签只查一次（N+1 落点）。
     */
    private List<ReviewQueueItem> toItems(List<ReviewQueueRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> articleIds = new ArrayList<>(rows.size());
        for (ReviewQueueRow row : rows) {
            articleIds.add(row.getId());
        }

        Map<Long, List<ReviewTag>> tagsByArticle = new HashMap<>();
        for (ReviewTagRow tagRow : reviewQueueMapper.selectTagsByArticleIds(articleIds)) {
            tagsByArticle.computeIfAbsent(tagRow.getArticleId(), key -> new ArrayList<>())
                    .add(new ReviewTag(tagRow.getId(), tagRow.getName()));
        }

        List<ReviewQueueItem> items = new ArrayList<>(rows.size());
        for (ReviewQueueRow row : rows) {
            items.add(new ReviewQueueItem(
                    row.getId(),
                    row.getTitle(),
                    new ReviewAuthor(row.getAuthorId(), row.getAuthorUsername()),
                    new ReviewCategory(row.getCategoryId(), row.getCategoryName()),
                    tagsByArticle.getOrDefault(row.getId(), List.of()),
                    row.getSubmittedAt(),
                    row.getScheduledPublishTime(),
                    row.getCurrentSubmissionId()));
        }
        return items;
    }
}
