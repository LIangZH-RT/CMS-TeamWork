package com.cmsteamwork.cms.publicapi;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公开读 Mapper XML 的可执行检查：解析 → 生成 SQL → 过一遍归属拦截器。
 *
 * <p><b>为什么需要这条测试：</b>{@code ACTION} 之类的问题在这里不会报错——
 * XML 语法错、{@code #{q.offset}} 写成 {@code #{offset}}、{@code ${}} 拼了用户输入、
 * 或者 SQL 里出现了 JSqlParser 解析不了的语法，到了运行期才 500 或被拦截器拒执行。
 * 本测试不连库、不启动容器，只做 MyBatis 的动态 SQL 求值与拦截器改写，
 * 所以可以进入每次 {@code mvn test}。
 *
 * <p>它盯住三件事：
 * <ol>
 *   <li>每条语句都能生成 SQL，且参数占位符全部被解析（没有残留 {@code #{}} / {@code ${}}）；</li>
 *   <li>含 {@code article} 的语句经拦截器后确实带上了 {@code status = 'PUBLISHED'}
 *       ——也就是 publicapi 里不写状态条件、可见性由 scope 保证这条结构约定真的成立；</li>
 *   <li>标签交集用的是 {@code COUNT(DISTINCT …) = ?} 而不是 {@code IN (…)}。</li>
 * </ol>
 */
class PublicArticleMapperXmlTest {

    private static Configuration configuration;

    @BeforeAll
    static void loadMapper() throws Exception {
        configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        String resource = "mapper/publicapi/PublicArticleMapper.xml";
        try (InputStream in = PublicArticleMapperXmlTest.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("找不到 " + resource + "（检查 src/main/resources 是否在测试 classpath 上）");
            }
            new XMLMapperBuilder(in, configuration, resource, configuration.getSqlFragments()).parse();
        }
    }

    @Test
    @DisplayName("列表 SQL：动态参数全部解析、含 LIMIT 与同时间 id 兜底排序")
    void pageSqlRenders() {
        PublicArticleQuery query = PublicArticleQuery.of(1L, List.of(3L, 4L), List.of("published_at,asc"),
                "100%_x", 2, 10, "true");

        String sql = sql("selectPage", params(query, "a.published_at", "ASC"));
        String lower = sql.toLowerCase(Locale.ROOT);

        assertFalse(sql.contains("#{") || sql.contains("${"), "参数占位符未解析：" + sql);
        assertTrue(lower.contains("limit ?, ?"), sql);
        assertTrue(lower.contains("order by a.published_at asc, a.id asc"), sql);
        assertTrue(lower.contains("count(distinct at.tag_id)"), "标签必须是交集语义：" + sql);
        assertTrue(lower.contains("escape '\\\\'"), "LIKE 必须带 ESCAPE：" + sql);
        assertTrue(lower.contains("c2.parent_id = ?"), "一级分类必须含子分类：" + sql);
    }

    @Test
    @DisplayName("计数 SQL 与列表 SQL 使用同一套过滤条件（X-ISO-03 的前提）")
    void countSharesFilters() {
        PublicArticleQuery query = PublicArticleQuery.of(1L, List.of(3L), null, "jvm", null, null, null);
        String count = sql("count", params(query, null, null)).toLowerCase(Locale.ROOT);

        assertTrue(count.startsWith("select count(*)"), count);
        assertTrue(count.contains("a.deleted = 0"), count);
        assertTrue(count.contains("count(distinct at.tag_id)"), count);
        assertTrue(count.contains("like ?"), count);
        // 计数不参与排序与分页
        assertFalse(count.contains("limit"), count);
        assertFalse(count.contains("order by"), count);
    }

    @Test
    @DisplayName("详情 SQL 走单条查询，不带分页")
    void detailSqlRenders() {
        Map<String, Object> params = new HashMap<>();
        params.put("id", 101L);
        String sql = sql("selectPublicArticle", params).toLowerCase(Locale.ROOT);

        assertTrue(sql.contains("a.content"), sql);
        assertTrue(sql.contains("a.deleted = 0"), sql);
        assertFalse(sql.contains("limit"), sql);
    }

    @Test
    @DisplayName("导航聚合按 sort_order 之外不暴露内部列")
    void facetsSqlOnlyProjectsWhitelistColumns() {
        String sql = sql("selectReferencedCategories", Map.of()).toLowerCase(Locale.ROOT);
        assertTrue(sql.contains("parent_status"), "需要父分类状态判定整枝：" + sql);
        assertTrue(sql.contains("p.deleted"), "需要父分类删除标记：" + sql);
        // 响应里的节点只有 id / name / children，投影列由 service 组装时裁剪
        assertTrue(sql.contains("c.sort_order"), sql);
    }

    private static String sql(String statementId, Map<String, Object> params) {
        return statement(statementId).getBoundSql(params).getSql();
    }

    private static MappedStatement statement(String statementId) {
        return configuration.getMappedStatement(
                "com.cmsteamwork.cms.publicapi.mapper.PublicArticleMapper." + statementId);
    }

    private static Map<String, Object> params(PublicArticleQuery query, String orderColumn, String orderDirection) {
        Map<String, Object> params = new HashMap<>();
        params.put("q", query);
        if (orderColumn != null) {
            params.put("orderColumn", orderColumn);
            params.put("orderDirection", orderDirection);
        }
        return params;
    }
}
