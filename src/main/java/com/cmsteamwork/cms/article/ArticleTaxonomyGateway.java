package com.cmsteamwork.cms.article;

import com.cmsteamwork.cms.article.mapper.ArticleTaxonomyMapper;
import com.cmsteamwork.cms.article.query.CategoryRow;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * 文章保存时的分类 / 标签校验与关联替换（<b>临时适配，表所有者 F</b>；api-spec §6.2 / §6.4）。
 *
 * <p>team-division §2.1 C 的原设计是调用 F 的 {@code TaxonomyService.replaceArticleTags}
 * 与分类校验方法，但 F 的 {@code taxonomy/} 尚未合入。文章保存不能因此缺一条路径，
 * 所以按「端口 + 适配」的思路把这两件事收在本类：<b>调用点只有本类一处</b>，
 * F 合入后把方法体换成委托他的 Service 即可，{@code ArticleService} 不用改。
 *
 * <p>校验口径（BR-TAX-001、BR-TAX-008）：
 * <ul>
 *   <li>分类不存在 / 已逻辑删除 → {@code 400 REFERENCE_INVALID}（40008）；</li>
 *   <li>分类或它的父分类已停用 → {@code 400 CATEGORY_DISABLED}（40015，D7）；</li>
 *   <li>标签 ID 不存在 / 已删除 → {@code 400 REFERENCE_INVALID}；重复 ID 先按集合去重，
 *       不因重复而报错（全量替换语义下重复没有意义）。</li>
 * </ul>
 * 这里只读分类与标签，<b>不写</b>这两张表；{@code article_tag} 只改「指定文章」的关联行。
 */
@Component
public class ArticleTaxonomyGateway {

    private final ArticleTaxonomyMapper taxonomyMapper;

    public ArticleTaxonomyGateway(ArticleTaxonomyMapper taxonomyMapper) {
        this.taxonomyMapper = taxonomyMapper;
    }

    /** 校验分类可被文章引用（必填由调用方先判）。 */
    public void requireSelectableCategory(Long categoryId) {
        CategoryRow category = taxonomyMapper.selectCategory(categoryId);
        if (category == null || category.isDeleted()) {
            throw new ApiException(ErrorCode.REFERENCE_INVALID);
        }
        if ("DISABLED".equals(category.getStatus())) {
            throw new ApiException(ErrorCode.CATEGORY_DISABLED);
        }
        // 一级分类停用后，挂在它下面的二级分类同样不可选（BR-TAX-008 的父子一致口径）；
        // 父分类已被逻辑删除按「不存在」处理（api-spec §6.4 v2.6 说明）
        if (category.getParentId() != null) {
            CategoryRow parent = taxonomyMapper.selectCategory(category.getParentId());
            if (parent == null || parent.isDeleted()) {
                throw new ApiException(ErrorCode.REFERENCE_INVALID);
            }
            if ("DISABLED".equals(parent.getStatus())) {
                throw new ApiException(ErrorCode.CATEGORY_DISABLED);
            }
        }
    }

    /** 校验标签集合全部存在且未删除。空集合合法（标签非必填）。 */
    public void requireExistingTags(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>(tagIds);
        int existing = taxonomyMapper.countExistingTags(unique);
        if (existing != unique.size()) {
            throw new ApiException(ErrorCode.REFERENCE_INVALID);
        }
    }

    /**
     * 全量替换标签关联（同一事务内由调用方保证）。
     *
     * <p>先删后插：{@code article_tag} 是纯关联表，没有独立字段，全量替换比 diff 更简单，
     * 也避免「同一事务里先插后删」触发唯一键冲突。
     */
    public void replaceTags(long articleId, List<Long> tagIds) {
        taxonomyMapper.deleteArticleTags(articleId);
        if (tagIds == null || tagIds.isEmpty()) {
            return;
        }
        taxonomyMapper.insertArticleTags(articleId, new LinkedHashSet<>(tagIds));
    }
}
