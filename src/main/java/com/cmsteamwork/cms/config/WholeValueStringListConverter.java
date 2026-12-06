package com.cmsteamwork.cms.config;

import org.springframework.core.convert.converter.Converter;

import java.util.List;

/**
 * 把一个查询参数值转成「只含这一个值」的列表，<b>不按逗号拆分</b>。
 *
 * <p>Spring 默认的 {@code StringToCollectionConverter} 会把 {@code ?sort=updated_at,desc}
 * 拆成 {@code ["updated_at", "desc"]}。但 api-spec §4.1（BR-SEARCH-007）规定 {@code sort}
 * 的形态是「字段,方向」，逗号属于值本身；被拆开后 {@code ArticleFilter}、
 * {@code PublicArticleQuery}、{@code SortParser} 拿到的每一项都只有半段，直接抛
 * {@code 400 40018}，表现为整页加载失败：
 * <ul>
 *   <li>#6 {@code GET /api/articles} —— 后台「我的文章」「全部文章」默认就带 {@code sort}，一进页面即失败；</li>
 *   <li>#30 {@code GET /api/public/articles} —— 前台切到「最早发布」才带 {@code sort}；</li>
 *   <li>#44 {@code GET /api/admin/operation-logs} —— 后台「操作日志」。</li>
 * </ul>
 *
 * <p><b>只影响单个参数值。</b>「可重复传多次」的契约形态
 * （{@code ?sort=title,asc&sort=updated_at,desc}）在名字解析阶段拿到的是 {@code String[]}，
 * 走数组到集合的转换，不经过本类，行为不变。
 *
 * <p><b>影响面限于 {@code List<String>} 类型的查询参数</b>：{@code tag_ids} 这类
 * {@code List<Long>}、{@code q} / {@code keyword} 这类 {@code String} 都不经过这里。
 * #6 的 {@code status} 也在影响面内，但它的契约形态是重复传参
 * （{@code status=DRAFT&status=REJECTED}），不依赖逗号简写，结果不变。
 *
 * <p>为什么修在绑定层：解析器拿到的是 {@code getParameterValues} 的结果，
 * {@code sort=title,asc&sort=updated_at,desc} 与 {@code sort=title&sort=asc} 在那一层
 * 都是两个字符串，原始形态已经丢失，靠「把相邻两项拼回去」无法可靠区分。
 */
public final class WholeValueStringListConverter implements Converter<String, List<String>> {

    /** 无状态，可安全复用。 */
    public static final WholeValueStringListConverter INSTANCE = new WholeValueStringListConverter();

    private WholeValueStringListConverter() {
    }

    @Override
    public List<String> convert(String source) {
        // 空串（?sort= / ?status=）与改前一致：当作「一个值也没给」，不是「给了一个空值」。
        // 默认转换器对空串同样得到空列表，保持这一点才不会让 ?status= 从「忽略」变成 400。
        return source.isEmpty() ? List.of() : List.of(source);
    }
}
