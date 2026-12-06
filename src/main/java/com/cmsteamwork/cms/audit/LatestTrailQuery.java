package com.cmsteamwork.cms.audit;

import com.cmsteamwork.cms.audit.mapper.LatestTrailQueryMapper;
import com.cmsteamwork.cms.audit.query.LatestTrailRow;
import com.cmsteamwork.cms.common.enums.AuditAction;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 最近驳回 / 下架的只读查询（<b>归属 H</b>，architecture.md §5.6、SRS §7.2（3））。
 *
 * <p>对外只提供两件事：
 * <ul>
 *   <li>{@link #latestEvents(Collection)}：文章列表的「最近一次驳回或下架」，
 *       输入必须是<b>已过滤、已分页</b>的文章 ID；一次窗口查询，不是 N+1；</li>
 *   <li>{@link #latestByAction(long, AuditAction)}：文章详情的按类型最新一条。</li>
 * </ul>
 *
 * <p><b>不是留痕列表</b>（那是 #19，见 {@link AuditLogQueryService}）：
 * 这里只回答「最近一次原因是什么」，不返回全部历史，也不接受分页。
 */
// H：列表的“最近一次驳回/下架”查询。一次窗口查询搞定一批文章，避免 N+1。
@Service
public class LatestTrailQuery {

    private final LatestTrailQueryMapper mapper;

    public LatestTrailQuery(LatestTrailQueryMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * @param articleIds 已经过归属过滤、已经分页的文章 ID；为空时返回空 Map，不查库
     * @return 文章 ID → 最近一条驳回 / 下架；从未发生的文章不在结果里
     */
    public Map<Long, LatestTrailRow> latestEvents(Collection<Long> articleIds) {
        // 传进来的文章 id 必须已经按 scope 过滤并分页，不能先查全量。
        if (articleIds == null || articleIds.isEmpty()) {
            return Map.of();
        }
        List<LatestTrailRow> rows = mapper.selectLatestEvents(articleIds);
        Map<Long, LatestTrailRow> result = new LinkedHashMap<>(rows.size());
        for (LatestTrailRow row : rows) {
            result.put(row.getArticleId(), row);
        }
        return result;
    }

    /**
     * @param action 只接受 {@code REJECT} / {@code UNPUBLISH}
     * @return 从未发生时为 {@code null}
     */
    public LatestTrailRow latestByAction(long articleId, AuditAction action) {
        if (action != AuditAction.REJECT && action != AuditAction.UNPUBLISH) {
            throw new IllegalArgumentException("最近事件只支持 REJECT / UNPUBLISH：" + action);
        }
        return mapper.selectLatestByAction(articleId, action.code());
    }
}
