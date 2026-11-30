package com.cmsteamwork.cms.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明某个 Mapper 方法<b>不受归属 scope 过滤</b>（<b>归属 F</b>，architecture.md §5.3）。
 *
 * <p>默认规则是：所有针对 {@code article} 的读查询都追加 {@code author_id} 或
 * {@code status = 'PUBLISHED'}。极少数查询必须看「全部作者的文章」，例如
 * BR-TAX-004 的引用保护（被<b>任意</b>未删除文章引用就不能删标签）。
 *
 * <p>使用门槛：只允许写在<b>本模块的只读 Mapper 方法</b>上，返回值只能是布尔值或
 * id 集合，<b>不得返回任何文章内容</b>。当前唯一的两个使用者是
 * {@code TaxonomyReferenceMapper} 的引用检查方法。新增使用者需要在 PR 里说明理由，
 * 并由 A / B 审核（这是归属隔离唯一一处显式例外）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ArticleScopeExempt {
}
