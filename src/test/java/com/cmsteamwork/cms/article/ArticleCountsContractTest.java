package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.mapper.ArticleQueryMapper;
import com.cmsteamwork.cms.article.query.ArticleMediaRow;
import com.cmsteamwork.cms.article.query.ArticleRow;
import com.cmsteamwork.cms.article.query.ArticleTagRow;
import com.cmsteamwork.cms.article.query.StatusCountRow;
import com.cmsteamwork.cms.publicapi.PublicArticleQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #32 与 #6 的计数口径一致性（X-ISO-03），以及公开 / 后台关键字转义的一致性。
 *
 * <p><b>要证明的命题：</b>同一组筛选参数传给 #6 与 #32 时，#32 的 {@code total}
 * 必须等于 #6 不带 {@code status} 时的 {@code total}。这条不是靠「两份代码写得一样」，
 * 而是靠<b>同一个</b> {@link ArticleQueryMapper#countByStatus} 与<b>同一份</b> {@link ArticleFilter}
 * 构造——本测试用一个记录型 Mapper 证明「到达 SQL 层的条件对象确实是同一份」。
 *
 * <p>后半部分是 v0.3 / v2.6 对齐：公开列表的 {@code q} 与后台 {@code keyword} 的转义规则一致，
 * 否则 M4 从契约 mock 切到真实后端时，同一关键字在两侧会命中不同文章。
 */
class ArticleCountsContractTest {

    @Test
    @DisplayName("#32 忽略 status / page / page_size / sort，其余条件与 #6 相同")
    void countsIgnoreStatusAndPaging() {
        RecordingArticleQueryMapper mapper = new RecordingArticleQueryMapper();
        ArticleQueryService service = new ArticleQueryService(mapper, null);
        ArticleScopeResolver.Viewer editor = new ArticleScopeResolver.Viewer(7L, false);

        service.countByStatus(countsFilter("jvm", List.of(3L)), editor);
        ArticleFilter seen = mapper.lastFilter;
        assertNull(seen.getStatuses(), "#32 的计数条件不能带状态筛选");
        assertEquals("jvm", seen.getKeywordEscaped(), "关键字必须保留");
        assertEquals(List.of(3L), seen.getTagIds(), "标签必须保留");
    }

    @Test
    @DisplayName("#32 返回固定 6 个状态键，没有数据的状态为 0")
    void countsAlwaysReturnSixStates() {
        RecordingArticleQueryMapper mapper = new RecordingArticleQueryMapper();
        mapper.countsOverride = List.of(statusCount("DRAFT", 2L), statusCount("PUBLISHED", 5L));
        ArticleQueryService service = new ArticleQueryService(mapper, null);

        Map<String, Long> byStatus = service.countByStatus(
                countsFilter(null, null), new ArticleScopeResolver.Viewer(7L, false));

        assertEquals(List.of("DRAFT", "PENDING_REVIEW", "REJECTED", "SCHEDULED", "PUBLISHED", "UNPUBLISHED"),
                new ArrayList<>(byStatus.keySet()));
        assertEquals(2L, byStatus.get("DRAFT"));
        assertEquals(0L, byStatus.get("REJECTED"));
        assertEquals(7L, byStatus.values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    @DisplayName("编辑的 #32 带本人归属；管理员的 #32 不带（与 #6 同一套 scope）")
    void countsShareOwnershipScope() {
        RecordingArticleQueryMapper mapper = new RecordingArticleQueryMapper();
        ArticleQueryService service = new ArticleQueryService(mapper, null);
        ArticleFilter filter = countsFilter(null, null);

        service.countByStatus(filter, new ArticleScopeResolver.Viewer(7L, false));
        assertEquals(7L, mapper.lastScopeAuthorId, "编辑只能统计本人");

        service.countByStatus(filter, new ArticleScopeResolver.Viewer(7L, true));
        assertNull(mapper.lastScopeAuthorId, "管理员统计全部");
    }

    @Test
    @DisplayName("公开列表的 q 与后台 keyword 的 LIKE 转义一致（% _ 按字面）")
    void publicKeywordEscapesLikeBackend() {
        String backend = ArticleFilter.of(null, null, null, "100%_x", null, null, null, null,
                null, null, null, null, 1, 1).getKeywordEscaped();
        String publicQuery = PublicArticleQuery.of(null, null, null, "100%_x", 1, 10, null)
                .getKeywordLike().replaceAll("^%|%$", "");
        assertEquals(backend, publicQuery);
    }

    @Test
    @DisplayName("匿名请求不需要 CurrentUserHolder 也能解析公开列表参数")
    void publicQueryNeedsNoCurrentUser() {
        // 匿名请求不经过 AuthInterceptor，因此 publicapi 的解析路径不能碰 CurrentUserHolder
        PublicArticleQuery query = PublicArticleQuery.of(null, null, null, "jvm", 1, 10, null);
        assertEquals("%jvm%", query.getKeywordLike());
    }

    @Test
    @DisplayName("计数接口的控制器不声明 status / page / sort：传入即忽略（api-spec §6.9 参数表）")
    void countsControllerHasNoVisibilityOrPagingParameters() {
        for (java.lang.reflect.Method method : ArticleCountsController.class.getDeclaredMethods()) {
            for (java.lang.reflect.Parameter parameter : method.getParameters()) {
                String name = parameter.getName().toLowerCase(java.util.Locale.ROOT);
                assertTrue(!name.equals("status") && !name.equals("page") && !name.equals("pagesize")
                                && !name.equals("sort"),
                        "计数接口不应接受 " + parameter.getName());
            }
        }
    }

    /** #32 的合法传参：没有 status / page / page_size / sort（api-spec §6.9）。 */
    private static ArticleFilter countsFilter(String keyword, List<Long> tagIds) {
        return ArticleFilter.of(null, null, tagIds, keyword, null, null, null, null,
                null, null, null, null, 1, 1);
    }

    private static StatusCountRow statusCount(String status, long total) {
        StatusCountRow row = new StatusCountRow();
        row.setStatus(status);
        row.setTotal(total);
        return row;
    }

    /** 记录到达 Mapper 层的条件对象，不连库。 */
    private static final class RecordingArticleQueryMapper implements ArticleQueryMapper {

        private ArticleFilter lastFilter;
        private Long lastScopeAuthorId;
        private List<StatusCountRow> countsOverride = List.of();

        @Override
        public List<ArticleRow> selectPage(ArticleFilter filter, Long scopeAuthorId, long offset, int limit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long count(ArticleFilter filter, Long scopeAuthorId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ArticleRow selectDetail(long id, Long scopeAuthorId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<ArticleTagRow> selectTags(Collection<Long> ids) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<ArticleMediaRow> selectMedia(Collection<Long> ids) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<StatusCountRow> countByStatus(ArticleFilter filter, Long scopeAuthorId) {
            this.lastFilter = filter;
            this.lastScopeAuthorId = scopeAuthorId;
            return countsOverride;
        }
    }
}
