package com.cmsteamwork.cms.publicapi;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公开列表的参数解析与校验（api-spec §11.1；INV-10）。
 *
 * <p>两条最容易被写错、且错了不报错的规则在这里被钉住：
 * <ul>
 *   <li>{@code q} 的 {@code %} / {@code _} 必须按字面转义——不转义时 {@code q=%} 会返回全部文章；</li>
 *   <li>{@code sort} 只允许 {@code published_at,asc|desc}，其他一律 40018，不能「忽略后按默认排」，
 *       否则前端写错排序参数时页面看起来正常、行为却是错的。</li>
 * </ul>
 */
class PublicArticleQueryTest {

    private static PublicArticleQuery query(String q, List<String> sort, String withFacets,
                                            Integer page, Integer pageSize) {
        return PublicArticleQuery.of(null, null, sort, q, page, pageSize, withFacets);
    }

    @Test
    @DisplayName("q 的 \\ % _ 先转义再拼两侧 %（ESCAPE '\\' 语义）")
    void keywordIsEscapedBeforeWrapping() {
        assertEquals("%100\\%\\_x%", PublicArticleQuery.toLikePattern(" 100%_x "));
        assertEquals("%\\\\%", PublicArticleQuery.toLikePattern("\\"));
        assertNull(PublicArticleQuery.toLikePattern("   "), "全空白视为未传");
        assertNull(PublicArticleQuery.toLikePattern(null));
    }

    @Test
    @DisplayName("q 超过 100 个码点返回 40000；Unicode 按码点而非字符计")
    void keywordLengthIsCountedInCodePoints() {
        String hundredEmoji = "😀".repeat(100); // 100 个码点，200 个 char
        assertEquals("%" + hundredEmoji + "%", PublicArticleQuery.toLikePattern(hundredEmoji));

        ApiException ex = assertThrows(ApiException.class,
                () -> PublicArticleQuery.toLikePattern("a".repeat(101)));
        assertEquals(ErrorCode.PARAM_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("sort 只允许 published_at,asc|desc；重复时最后一个生效；其他字段 40018")
    void sortWhitelist() {
        assertFalse(query(null, null, null, null, null).isPublishedAsc(), "默认降序");
        assertTrue(query(null, List.of("published_at,asc"), null, null, null).isPublishedAsc());

        for (String illegal : List.of("title,asc", "published_at", "published_at,up", "published_at,asc,x")) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> query(null, List.of(illegal), null, null, null), illegal);
            assertEquals(ErrorCode.SORT_FIELD_INVALID, ex.getErrorCode(), illegal);
        }
    }

    @Test
    @DisplayName("with_facets 只接受字面量 true / false")
    void withFacetsIsLiteralBoolean() {
        assertTrue(query(null, null, "true", null, null).isWithFacets());
        assertFalse(query(null, null, "false", null, null).isWithFacets());
        assertFalse(query(null, null, null, null, null).isWithFacets());

        for (String illegal : List.of("1", "TRUE", "yes")) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> query(null, null, illegal, null, null), illegal);
            assertEquals(ErrorCode.PARAM_INVALID, ex.getErrorCode(), illegal);
        }
    }

    @Test
    @DisplayName("分页越界 40000；偏移量按 (page-1)*page_size 计算")
    void paginationBounds() {
        assertEquals(40L, query(null, null, null, 3, 20).getOffset());
        assertEquals(20, query(null, null, null, 3, 20).getLimit());

        for (int[] pair : new int[][]{{0, 20}, {1, 0}, {1, 101}}) {
            ApiException ex = assertThrows(ApiException.class,
                    () -> query(null, null, null, pair[0], pair[1]));
            assertEquals(ErrorCode.PARAM_INVALID, ex.getErrorCode());
        }
    }

    @Test
    @DisplayName("tag_ids 去重后参与 #{q.tagCount}；空值与重复值不会把交集基数撑大")
    void tagIdsAreDeduplicated() {
        PublicArticleQuery deduped = PublicArticleQuery.of(null,
                java.util.Arrays.asList(1L, 1L, null, 2L), null, null, null, null, null);
        assertEquals(List.of(1L, 2L), deduped.getTagIds());
        assertEquals(2, deduped.getTagCount());

        PublicArticleQuery empty = PublicArticleQuery.of(null, java.util.Arrays.asList((Long) null),
                null, null, null, null, null);
        assertNull(empty.getTagIds(), "只有空值等于未传");
        assertEquals(0, empty.getTagCount());
    }

    @Test
    @DisplayName("category_id=0 / tag_ids 含 0 且非空 → 400（api-spec §11.1 实现口径）")
    void nonPositiveIdsAreRejectedInsteadOfReturningEmptyList() {
        // 不校验会返回 200 空列表，而契约 mock 的 ID_RE 返回 400：
        // M4 去 mock 后同一请求在两只实现上给出不同结果，页面却不报错。
        assertThrows(ApiException.class,
                () -> PublicArticleQuery.of(0L, null, null, null, null, null, null));
        assertThrows(ApiException.class,
                () -> PublicArticleQuery.of(null, List.of(0L), null, null, null, null, null));
        assertThrows(ApiException.class,
                () -> PublicArticleQuery.of(null, List.of(-1L), null, null, null, null, null));
        // 空值仍是「未传」，不能被上面这条误伤
        assertEquals(1L, PublicArticleQuery.of(1L, null, null, null, null, null, null).getCategoryId());
    }

    @Test
    @DisplayName("公开查询参数里没有可以改变可见性的入口")
    void visibilityParametersDoNotExist() {
        // INV-10 在类型层面：PublicArticleQuery 的公开接口只接受这些，没有 status / author_id。
        // 用反射钉住——将来若有人「顺手」加一个 status 参数，这条测试会先失败。
        for (java.lang.reflect.Method method : PublicArticleQuery.class.getDeclaredMethods()) {
            assertFalse(method.getName().toLowerCase(java.util.Locale.ROOT).contains("status"),
                    "公开查询不应有状态入口：" + method.getName());
            assertFalse(method.getName().toLowerCase(java.util.Locale.ROOT).contains("author"),
                    "公开查询不应有作者入口：" + method.getName());
        }
    }
}
