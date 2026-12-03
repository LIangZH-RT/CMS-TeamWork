package com.cmsteamwork.cms.security;

import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 归属拦截器：派生表形态必须报错，不能静默放行（#24 评审 P4）。
 *
 * <p>拦截器解析不了 SQL 时抛异常是刻意的：放行等于越权。这条测试盯住的正是
 * 「{@code FROM (SELECT … FROM article) t} 既不追加条件也不报错」这一类缺口——
 * 它在仓库里目前没有调用方，但一旦出现就是七条读路径之外的一条新缺口。
 *
 * <p>{@code ArticleScopeContext#set} 是包级私有，本测试放在同包，测试代码属于
 * 「设置 scope 的唯一位置」的受控例外。
 */
class ArticleOwnershipInterceptorTest {

    private final ArticleOwnershipInterceptor interceptor = new ArticleOwnershipInterceptor();

    @AfterEach
    void clearScope() {
        ArticleScopeContext.clear();
    }

    @Test
    @DisplayName("FROM 派生表含 article 时抛异常，而不是静默放行")
    void derivedTableInFromIsRejected() {
        ArticleScopeContext.set(ArticleScope.owner(7L));
        BoundSql boundSql = boundSql("SELECT t.id FROM (SELECT id FROM article) t");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> interceptor.beforeQuery(null, statement, null, null, null, boundSql));
        // 消息含「无法解析 / 已拒绝执行」即说明没有静默放行；具体措辞可能随后续实现调整
        assertTrue(ex.getMessage().contains("拒绝执行"), ex.getMessage());
    }

    @Test
    @DisplayName("顶层 article 表正常追加作者条件")
    void plainSelectStillRewrites() {
        ArticleScopeContext.set(ArticleScope.owner(7L));
        BoundSql boundSql = boundSql("SELECT a.id FROM article a WHERE a.deleted = 0");

        interceptor.beforeQuery(null, statement, null, null, null, boundSql);
        String rewritten = boundSql.getSql().toLowerCase(java.util.Locale.ROOT);
        assertTrue(rewritten.contains("author_id = 7"), rewritten);
    }

    @Test
    @DisplayName("PUBLIC scope 追加已发布条件")
    void publicScopeAppendsPublished() {
        ArticleScopeContext.set(ArticleScope.PUBLIC);
        BoundSql boundSql = boundSql("SELECT a.id FROM article a");

        interceptor.beforeQuery(null, statement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().toLowerCase(java.util.Locale.ROOT).contains("published"),
                boundSql.getSql());
    }

    /** 拦截器按 {@code MappedStatement#getId} 查 {@code @ArticleScopeExempt}，因此这里必须给真实实例。 */
    private MappedStatement statement;

    private BoundSql boundSql(String sql) {
        Configuration configuration = new Configuration();
        statement = new MappedStatement.Builder(configuration,
                "com.cmsteamwork.cms.article.mapper.ArticleQueryMapper.selectPage",
                new StaticSqlSource(configuration, sql), SqlCommandType.SELECT).build();
        return new BoundSql(configuration, sql, List.of(), null);
    }
}
