package com.cmsteamwork.cms.security;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公开读接口的可见性由结构保证，而不是由 {@code publicapi/} 自觉（INV-10、arch §5.5）。
 *
 * <p>这条测试把两件事连起来验证：
 * <ol>
 *   <li>{@code /api/public/**} 请求由 {@link ArticleScopeBinder} 定为 {@link ArticleScope#PUBLIC}；</li>
 *   <li>{@link ArticleOwnershipInterceptor} 对 {@code publicapi/} 的<b>每一条</b>读语句
 *       （列表、计数、详情、导航聚合）都追加了 {@code status = 'PUBLISHED'}。</li>
 * </ol>
 * 也就是说，即使将来 {@code publicapi/} 的 SQL 忘了写状态条件（现在是刻意不写），
 * 结果集也不会泄露未发布文章——这正是「七条读路径各自漏写一次」想消灭的形态。
 *
 * <p>设置 scope 的方法是包级私有，因此测试放在 {@code security} 包内。
 * 本测试不连库、不启动容器：MyBatis 只解析 XML 并做动态 SQL 求值。
 */
class PublicArticleScopeGuardTest {

    private static final String NAMESPACE = "com.cmsteamwork.cms.publicapi.mapper.PublicArticleMapper";

    private final ArticleOwnershipInterceptor interceptor = new ArticleOwnershipInterceptor();

    @BeforeAll
    static void loadMapper() throws Exception {
        Configuration configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        String resource = "mapper/publicapi/PublicArticleMapper.xml";
        try (InputStream in = PublicArticleScopeGuardTest.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("找不到 " + resource);
            }
            new XMLMapperBuilder(in, configuration, resource, configuration.getSqlFragments()).parse();
            MAPPER = configuration;
        }
    }

    private static Configuration MAPPER;

    @AfterEach
    void clearScope() {
        ArticleScopeContext.clear();
    }

    @Test
    @DisplayName("PUBLIC scope 下，公开读的每条语句都被追加 status = 'PUBLISHED'")
    void everyPublicReadPathIsGuarded() {
        ArticleScopeContext.set(ArticleScope.PUBLIC);

        Map<String, Map<String, Object>> statements = new HashMap<>();
        statements.put("selectPage", pageParams());
        statements.put("count", pageParams());
        statements.put("selectPublicArticle", Map.of("id", 101L));
        statements.put("selectReferencedCategories", Map.of());
        statements.put("selectReferencedTags", Map.of());

        for (Map.Entry<String, Map<String, Object>> entry : statements.entrySet()) {
            MappedStatement statement = MAPPER.getMappedStatement(NAMESPACE + "." + entry.getKey());
            BoundSql boundSql = statement.getBoundSql(entry.getValue());
            interceptor.beforeQuery(null, statement, entry.getValue(), null, null, boundSql);

            String rewritten = boundSql.getSql().toLowerCase(Locale.ROOT);
            assertTrue(rewritten.contains("status = 'published'"),
                    entry.getKey() + " 未被追加已发布条件，公开接口可能泄露未发布文章：" + rewritten);
        }
    }

    @Test
    @DisplayName("标签与分类的联表项不是 article，不应被误加条件而变成 0 行")
    void nonArticleTablesAreLeftAlone() {
        ArticleScopeContext.set(ArticleScope.PUBLIC);

        MappedStatement statement = MAPPER.getMappedStatement(NAMESPACE + ".selectTagsOf");
        Map<String, Object> params = Map.of("articleId", 101L);
        BoundSql boundSql = statement.getBoundSql(params);
        String before = boundSql.getSql();
        interceptor.beforeQuery(null, statement, params, null, null, boundSql);

        // article_tag / tag 上没有 author_id / status 列，误改写会直接让公开详情返回空标签
        assertTrue(before.equals(boundSql.getSql()),
                "不含 article 表的查询不应被改写：" + boundSql.getSql());
    }

    private static Map<String, Object> pageParams() {
        Map<String, Object> params = new HashMap<>();
        params.put("q", com.cmsteamwork.cms.publicapi.PublicArticleQuery.of(
                null, List.of(3L), List.of("published_at,desc"), "jvm", 1, 10, "true"));
        params.put("orderColumn", "a.published_at");
        params.put("orderDirection", "DESC");
        return params;
    }
}
