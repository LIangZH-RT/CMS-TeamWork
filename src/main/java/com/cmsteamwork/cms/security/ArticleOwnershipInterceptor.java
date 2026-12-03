package com.cmsteamwork.cms.security;

import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 给所有针对 {@code article} 的 SELECT 追加归属 / 状态条件（<b>归属 F</b>，
 * architecture.md §5.3 第二层、SRS BR-ISO-003、INV-02）。
 *
 * <p>解决的是「七条读路径各自漏写一次条件，而漏写不报错」的问题：列表、筛选、计数、
 * 留痕、审核队列、媒体判权、公开接口都由这一处统一追加。
 *
 * <p>只改写 SELECT，改写范围包括顶层查询、UNION 的每个分支，以及 JOIN 里的
 * {@code article} 表；<b>子查询不追加</b>——这是有意的，BR-TAX-004 的引用检查
 * （{@code EXISTS (SELECT 1 FROM article …)}）必须看到全部作者的文章。
 * 该例外只存在于本模块的只读 Mapper 方法上，并用 {@link ArticleScopeExempt} 显式登记。
 *
 * <p>解析失败时<b>抛异常而不是放行</b>：解析不了就无法保证条件已追加，放行等于静默越权。
 */
public class ArticleOwnershipInterceptor implements InnerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ArticleOwnershipInterceptor.class);

    private static final String ARTICLE_TABLE = "article";

    /** Mapper 方法 → 是否带 {@link ArticleScopeExempt}（按 MappedStatement id 缓存）。 */
    private static final Map<String, Boolean> EXEMPT_CACHE = new ConcurrentHashMap<>();

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
                            ResultHandler resultHandler, BoundSql boundSql) {
        ArticleScope scope = ArticleScopeContext.current();
        if (scope == null) {
            // 非 HTTP 请求线程（定时任务等）：不追加。HTTP 请求全部经过 ArticleScopeBinder。
            return;
        }
        if (!scope.filtersArticle() || isExempt(ms)) {
            return;
        }

        String sql = boundSql.getSql();
        if (sql == null || !sql.toLowerCase(Locale.ROOT).contains(ARTICLE_TABLE)) {
            return;
        }

        String rewritten;
        try {
            rewritten = rewrite(sql, scope);
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "归属拦截器无法解析 SQL，已拒绝执行以避免越权（检查该查询是否含 MySQL 专有语法）：" + sql, ex);
        }
        if (rewritten != null && !rewritten.equals(sql)) {
            PluginUtils.mpBoundSql(boundSql).sql(rewritten);
            log.debug("归属闸追加条件：scope={} sql={}", scope.kind(), rewritten);
        }
    }

    /** 解析并改写，返回新 SQL；没有出现 {@code article} 表时返回 {@code null}。 */
    private String rewrite(String sql, ArticleScope scope) throws Exception {
        Statement statement = CCJSqlParserUtil.parse(sql);
        if (!(statement instanceof Select select)) {
            return null;
        }
        boolean applied = apply(select, scope);
        return applied ? select.toString() : null;
    }

    private boolean apply(Select select, ArticleScope scope) {
        if (select instanceof PlainSelect plainSelect) {
            return applyToPlainSelect(plainSelect, scope);
        }
        if (select instanceof SetOperationList setOperationList) {
            boolean applied = false;
            for (Select child : setOperationList.getSelects()) {
                applied |= apply(child, scope);
            }
            return applied;
        }
        if (select instanceof ParenthesedSelect parenthesedSelect) {
            return apply(parenthesedSelect.getSelect(), scope);
        }
        return false;
    }

    private boolean applyToPlainSelect(PlainSelect plainSelect, ArticleScope scope) {
        boolean applied = false;
        if (plainSelect.getFromItem() instanceof Table table && isArticle(table)) {
            addCondition(plainSelect, table, scope);
            applied = true;
        }
        List<Join> joins = plainSelect.getJoins();
        if (joins != null) {
            for (Join join : joins) {
                if (join.getRightItem() instanceof Table table && isArticle(table)) {
                    addCondition(plainSelect, table, scope);
                    applied = true;
                } else if (join.getRightItem() != null
                        && !(join.getRightItem() instanceof Table)
                        && mentionsArticle(join.getRightItem())) {
                    // P4：JOIN 右项是派生表 / 子查询且文本里含 article 时同样不能静默放行。
                    throw new IllegalStateException("归属闸无法改写 JOIN 派生表，已拒绝执行："
                            + join.getRightItem());
                }
            }
        }
        if (!applied && (plainSelect.getFromItem() == null
                || !(plainSelect.getFromItem() instanceof Table))) {
            // P4：FROM 是派生表 / 子查询。若文本里仍出现 article，说明归属条件没被追加，
            // 静默放行等于越权（BR-ISO-003、arch §5.3 的「七条读路径全覆盖」）。
            // 返回 null 会让 beforeQuery 静默通过，所以这里直接抛 500。
            if (mentionsArticle(plainSelect.getFromItem())) {
                throw new IllegalStateException("归属闸无法改写 FROM 派生表，已拒绝执行："
                        + plainSelect.getFromItem());
            }
        }
        return applied;
    }

    /**
     * 派生表 / 子查询里是否出现 {@code article} 表。
     *
     * <p>这些节点的 {@code toString()} 就是其 SQL 原文，因此这里用文本判定而不是再遍历 AST——
     * 目的是「宁可报 500 也不静默放行」，判定精度只要不产生漏判即可。
     */
    private boolean mentionsArticle(Object item) {
        if (item == null) {
            return false;
        }
        return item.toString().toLowerCase(Locale.ROOT).contains(ARTICLE_TABLE);
    }

    private void addCondition(PlainSelect plainSelect, Table table, ArticleScope scope) {
        String qualifier = table.getAlias() != null ? table.getAlias().getName() : table.getName();
        String condition = scope.isPublic()
                ? qualifier + ".status = 'PUBLISHED'"
                : qualifier + ".author_id = " + scope.ownerId();
        String where = plainSelect.getWhere() == null
                ? condition
                : "(" + plainSelect.getWhere() + ") AND " + condition;
        try {
            plainSelect.setWhere(CCJSqlParserUtil.parseCondExpression(where));
        } catch (Exception ex) {
            throw new IllegalStateException("无法构造归属条件：" + where, ex);
        }
    }

    private boolean isArticle(Table table) {
        String name = table.getName();
        return name != null && (ARTICLE_TABLE.equalsIgnoreCase(name)
                || name.toLowerCase(Locale.ROOT).endsWith("." + ARTICLE_TABLE));
    }

    /**
     * 判断 Mapper 方法是否显式声明了 {@link ArticleScopeExempt}。
     * 反射结果按 statement id 缓存，避免每个查询都做一次类加载。
     */
    private boolean isExempt(MappedStatement mappedStatement) {
        String statementId = mappedStatement.getId();
        return EXEMPT_CACHE.computeIfAbsent(statementId, id -> {
            int separator = id.lastIndexOf('.');
            if (separator <= 0) {
                return false;
            }
            String className = id.substring(0, separator);
            String methodName = id.substring(separator + 1);
            try {
                Class<?> mapperType = Class.forName(className);
                for (Method method : mapperType.getMethods()) {
                    if (method.getName().equals(methodName)
                            && method.isAnnotationPresent(ArticleScopeExempt.class)) {
                        return true;
                    }
                }
            } catch (ClassNotFoundException ex) {
                log.warn("归属拦截器无法解析 Mapper 类型：{}", className);
            }
            return false;
        });
    }
}
