package com.cmsteamwork.cms.taxonomy;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import com.cmsteamwork.cms.common.enums.CategoryStatus;
import com.cmsteamwork.cms.taxonomy.dto.CategoryCreateRequest;
import com.cmsteamwork.cms.taxonomy.dto.CategorySortRequest;
import com.cmsteamwork.cms.taxonomy.dto.CategoryUpdateRequest;
import com.cmsteamwork.cms.taxonomy.dto.CategoryView;
import com.cmsteamwork.cms.taxonomy.dto.PageResult;
import com.cmsteamwork.cms.taxonomy.dto.TagView;
import com.cmsteamwork.cms.taxonomy.entity.Category;
import com.cmsteamwork.cms.taxonomy.entity.Tag;
import com.cmsteamwork.cms.taxonomy.mapper.ArticleTagMapper;
import com.cmsteamwork.cms.taxonomy.mapper.CategoryMapper;
import com.cmsteamwork.cms.taxonomy.mapper.TagMapper;
import com.cmsteamwork.cms.taxonomy.mapper.TaxonomyReferenceMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 分类与标签服务（<b>归属 F</b>，SRS FR-TAX-001～006、BR-TAX-001～009，api-spec §9）。
 *
 * <p>三件数据库不会替你做的事（schema.md §6.3 的 TAX-01～03），都在本类显式实现：
 * <ol>
 *   <li><b>引用保护</b>（TAX-01）：{@code SELECT … FOR UPDATE} 锁住分类 / 标签行后，
 *       再查「是否被任意未删除文章引用」；被引用时改名、改父级、删除都返回 {@code 409 40904}。
 *       逻辑删除后外键 RESTRICT 不再生效，这一步不能省。</li>
 *   <li><b>两级与成环</b>（TAX-02）：父分类必须存在、未删除且是一级分类；有子分类的一级分类
 *       不能挂到别的分类下。</li>
 *   <li><b>保存端加锁</b>（TAX-03，给 C 用）：保存文章时对所选分类 / 标签加 {@code FOR SHARE}，
 *       与这里的 {@code FOR UPDATE} 互斥，避免「文章挂到刚被删除的标签上」。</li>
 * </ol>
 *
 * <p>重名一律交给数据库唯一键（不区分大小写），捕获 {@link DuplicateKeyException} 后
 * 映射为 {@code 409 40906}；先查再插在并发下会漏，唯一键才是正确做法。
 */
@Service
public class TaxonomyService {

    private static final int MAX_BATCH_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int NAME_MAX_LENGTH = 50;

    private final CategoryMapper categoryMapper;
    private final TagMapper tagMapper;
    private final ArticleTagMapper articleTagMapper;
    private final TaxonomyReferenceMapper referenceMapper;

    public TaxonomyService(CategoryMapper categoryMapper,
                           TagMapper tagMapper,
                           ArticleTagMapper articleTagMapper,
                           TaxonomyReferenceMapper referenceMapper) {
        this.categoryMapper = categoryMapper;
        this.tagMapper = tagMapper;
        this.articleTagMapper = articleTagMapper;
        this.referenceMapper = referenceMapper;
    }

    // ==================== #20 分类树 ====================

    /**
     * #20 {@code GET /api/categories}：返回两级分类树。
     *
     * <p>一次全量查出再在内存组树（schema.md §7），不做「每个父分类查一次子分类」的 N+1。
     * 传 {@code status=ENABLED} 时，父分类停用则其子分类一并隐藏（BR-TAX-008）。
     */
    @Transactional(readOnly = true)
    public List<CategoryView> categoryTree(CategoryStatus statusFilter) {
        List<Category> all = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getSortOrder)
                .orderByAsc(Category::getId));
        Set<Long> inUse = new HashSet<>(referenceMapper.selectReferencedCategoryIds());

        Map<Long, List<Category>> childrenByParent = all.stream()
                .filter(category -> category.getParentId() != null)
                .collect(Collectors.groupingBy(Category::getParentId));

        List<CategoryView> roots = new ArrayList<>();
        for (Category root : all) {
            if (root.getParentId() != null || !visible(root, statusFilter)) {
                continue;
            }
            List<CategoryView> children = new ArrayList<>();
            for (Category child : childrenByParent.getOrDefault(root.getId(), List.of())) {
                if (!visible(child, statusFilter)) {
                    continue;
                }
                children.add(toView(child, inUse.contains(child.getId()), List.of()));
            }
            roots.add(toView(root, inUse.contains(root.getId()), children));
        }
        return roots;
    }

    // ==================== #21 #22 #23 #38 #39 分类写操作 ====================

    /** #21 创建分类：仅管理员（权限已在 Controller 的 {@code @RequiresPermission} 判过）。 */
    @Transactional
    public CategoryView createCategory(CategoryCreateRequest request) {
        String name = normalizeName(request.name());
        Long parentId = request.parentId();
        if (parentId != null) {
            requireLevelOneParent(parentId);
        }
        int sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();

        Category category = new Category();
        category.setName(name);
        category.setParentId(parentId);
        category.setSortOrder(sortOrder);
        category.setStatus(CategoryStatus.ENABLED);
        try {
            categoryMapper.insert(category);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(ErrorCode.NAME_DUPLICATE);
        }
        return toView(category, false, List.of());
    }

    /** #22 修改名称与父分类：被引用时两者都不能改（BR-TAX-004）。 */
    @Transactional
    public CategoryView updateCategory(long id, CategoryUpdateRequest request) {
        Category current = categoryMapper.selectForUpdate(id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }

        String name = normalizeName(request.name());
        Long newParentId = request.parentId();
        if (newParentId != null) {
            if (newParentId == id) {
                throw new ApiException(ErrorCode.CATEGORY_DEPTH_EXCEEDED);
            }
            requireLevelOneParent(newParentId);
            // 自己还有子分类时不能再挂到别人下面（会变成三级）
            if (categoryMapper.countChildren(id) > 0) {
                throw new ApiException(ErrorCode.CATEGORY_DEPTH_EXCEEDED);
            }
        }

        boolean renamed = !current.getName().equals(name);
        boolean reparented = !Objects.equals(current.getParentId(), newParentId);
        if ((renamed || reparented) && referenceMapper.categoryInUse(id)) {
            throw new ApiException(ErrorCode.TAXONOMY_IN_USE);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        try {
            categoryMapper.updateNameAndParent(id, name, newParentId, now);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(ErrorCode.NAME_DUPLICATE);
        }
        return new CategoryView(id, name, newParentId, current.getSortOrder(), current.getStatus(),
                referenceMapper.categoryInUse(id), current.getCreatedAt(), now, List.of());
    }

    /** #23 删除分类：逻辑删除；有子分类 40908、被文章引用 40904。 */
    @Transactional
    public void deleteCategory(long id) {
        Category current = categoryMapper.selectForUpdate(id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (categoryMapper.countChildren(id) > 0) {
            throw new ApiException(ErrorCode.CATEGORY_HAS_CHILDREN);
        }
        if (referenceMapper.categoryInUse(id)) {
            throw new ApiException(ErrorCode.TAXONOMY_IN_USE);
        }
        categoryMapper.logicDelete(id, LocalDateTime.now(ZoneOffset.UTC));
    }

    /** #38 启停：不受引用保护限制（BR-TAX-008）。 */
    @Transactional
    public CategoryView updateCategoryStatus(long id, CategoryStatus status) {
        if (status == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        Category current = categoryMapper.selectForUpdate(id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        categoryMapper.updateStatus(id, status, now);
        return new CategoryView(id, current.getName(), current.getParentId(), current.getSortOrder(), status,
                referenceMapper.categoryInUse(id), current.getCreatedAt(), now, List.of());
    }

    /** #39 同级批量排序：单事务，任一条不合法则整批不生效（与 #40～#42 的逐条语义不同）。 */
    @Transactional
    public List<CategoryView> sortCategories(CategorySortRequest request) {
        List<CategorySortRequest.Item> items = request.items();
        if (items == null || items.isEmpty()) {
            throw new ApiException(ErrorCode.BATCH_SIZE_INVALID);
        }
        Long parentId = request.parentId();
        if (parentId != null) {
            Category parent = categoryMapper.selectForShare(parentId);
            if (parent == null) {
                throw new ApiException(ErrorCode.NOT_FOUND);
            }
            if (parent.getParentId() != null) {
                // api-spec §9.4.2 的错误清单里没有 40016；父级不是一级分类属于请求体不合法，
                // 按 PARAM_INVALID 返回（40016 只用于「创建 / 改父级后层级超过 2 级」）。
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
        }

        // api-spec §4.18 / §3.3 40017：数量校验在**去重之后**，1～50 条。
        // 重复 id 是请求里的冗余，不是错误，去重后照常执行。
        Set<Long> ids = new LinkedHashSet<>();
        for (CategorySortRequest.Item item : items) {
            if (item.id() == null || item.sortOrder() == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
            if (!ids.add(item.id())) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
        }
        if (ids.size() > MAX_BATCH_SIZE) {
            throw new ApiException(ErrorCode.BATCH_SIZE_INVALID);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<Long> locked = categoryMapper.selectIdsUnderParentForUpdate(parentId, List.copyOf(ids));
        if (locked.size() != ids.size()) {
            // 条目不存在、已删除或不属于该父级：整批回滚
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        for (CategorySortRequest.Item item : items) {
            int rows = categoryMapper.updateSortOrder(item.id(), item.sortOrder(), now);
            if (rows == 0) {
                throw new ApiException(ErrorCode.PARAM_INVALID);
            }
        }
        return listCategoriesUnder(parentId);
    }

    // ==================== #24 #25 #26 #27 标签 ====================

    /** #24 标签列表：关键字模糊 + 分页 + 排序白名单（{@code name} / {@code created_at}）。 */
    @Transactional(readOnly = true)
    public PageResult<TagView> listTags(String keyword, int page, int pageSize, String sort) {
        if (page < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        boolean[] direction = parseTagSort(sort);

        LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(Tag::getName, keyword.strip());
        }
        wrapper.orderBy(true, direction[0],
                direction[1] ? Tag::getName : Tag::getCreatedAt);
        wrapper.orderByAsc(Tag::getId);

        Page<Tag> result = tagMapper.selectPage(new Page<>(page, pageSize), wrapper);
        Set<Long> inUse = new HashSet<>(referenceMapper.selectReferencedTagIds());
        List<TagView> views = result.getRecords().stream()
                .map(tag -> toView(tag, inUse.contains(tag.getId())))
                .toList();
        return new PageResult<>(views, page, pageSize, result.getTotal());
    }

    /** #25 创建标签：编辑与管理员都可创建（BR-TAX-005）。 */
    @Transactional
    public TagView createTag(String rawName) {
        String name = normalizeName(rawName);
        Tag tag = new Tag();
        tag.setName(name);
        try {
            tagMapper.insert(tag);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(ErrorCode.NAME_DUPLICATE);
        }
        return toView(tag, false);
    }

    /** #26 修改标签名称：被任意未删除文章引用时拒绝（BR-TAX-004）。 */
    @Transactional
    public TagView renameTag(long id, String rawName) {
        String name = normalizeName(rawName);
        Tag current = tagMapper.selectForUpdate(id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (current.getName().equals(name)) {
            return toView(current, referenceMapper.tagInUse(id));
        }
        if (referenceMapper.tagInUse(id)) {
            throw new ApiException(ErrorCode.TAXONOMY_IN_USE);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        try {
            tagMapper.updateName(id, name, now);
        } catch (DuplicateKeyException ex) {
            throw new ApiException(ErrorCode.NAME_DUPLICATE);
        }
        return new TagView(id, name, false, current.getCreatedAt(), now);
    }

    /** #27 删除标签：逻辑删除；被引用时 40904。 */
    @Transactional
    public void deleteTag(long id) {
        Tag current = tagMapper.selectForUpdate(id);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if (referenceMapper.tagInUse(id)) {
            throw new ApiException(ErrorCode.TAXONOMY_IN_USE);
        }
        tagMapper.logicDelete(id, LocalDateTime.now(ZoneOffset.UTC));
    }

    // ==================== 对外端口（给 C 的文章保存 / 删除使用） ====================

    /**
     * TAX-03：保存文章（#7 / #9）时在<b>同一事务</b>里加锁并校验分类与标签。
     *
     * <p>{@code FOR SHARE} 与删除端 / 改名端的 {@code FOR UPDATE} 互斥：
     * 并发时两者串行，不会出现「文章挂到刚被删除的标签上」（BR-TAX-005）。
     *
     * @throws ApiException {@code 400 40008} 分类 / 标签不存在；{@code 400 40015} 分类或父分类已停用
     */
    @Transactional
    public void lockAndValidateForArticleSave(Long categoryId, List<Long> tagIds) {
        if (categoryId == null) {
            throw new ApiException(ErrorCode.REFERENCE_INVALID);
        }
        Category category = categoryMapper.selectForShare(categoryId);
        if (category == null) {
            throw new ApiException(ErrorCode.REFERENCE_INVALID);
        }
        if (category.getStatus() == CategoryStatus.DISABLED) {
            throw new ApiException(ErrorCode.CATEGORY_DISABLED);
        }
        if (category.getParentId() != null) {
            Category parent = categoryMapper.selectForShare(category.getParentId());
            if (parent == null) {
                throw new ApiException(ErrorCode.REFERENCE_INVALID);
            }
            // 父分类停用时子分类一并视为停用（BR-TAX-008）
            if (parent.getStatus() == CategoryStatus.DISABLED) {
                throw new ApiException(ErrorCode.CATEGORY_DISABLED);
            }
        }

        List<Long> distinctTagIds = distinctTagIds(tagIds);
        if (!distinctTagIds.isEmpty()) {
            List<Long> found = tagMapper.selectIdsForShare(distinctTagIds);
            if (found.size() != distinctTagIds.size()) {
                throw new ApiException(ErrorCode.REFERENCE_INVALID);
            }
        }
    }

    /**
     * 整体替换一篇文章的标签（#7 / #9 在同一事务内调用）。
     *
     * <p>先删后插：{@code article_tag} 是纯关联表，没有逻辑删除。
     * 传空集合表示清空标签。
     */
    @Transactional
    public void replaceArticleTags(long articleId, List<Long> tagIds) {
        articleTagMapper.deleteByArticleId(articleId);
        List<Long> distinctTagIds = distinctTagIds(tagIds);
        if (!distinctTagIds.isEmpty()) {
            articleTagMapper.insertBatch(articleId, distinctTagIds);
        }
    }

    /**
     * 文章逻辑删除时物理删除它的 {@code article_tag} 行（BR-DEL-004）。
     * 必须在标记删除文章之前调用（外键 RESTRICT）。
     */
    @Transactional
    public void removeArticleTags(long articleId) {
        articleTagMapper.deleteByArticleId(articleId);
    }

    // ==================== 内部工具 ====================

    private List<CategoryView> listCategoriesUnder(Long parentId) {
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<>();
        if (parentId == null) {
            wrapper.isNull(Category::getParentId);
        } else {
            wrapper.eq(Category::getParentId, parentId);
        }
        wrapper.orderByAsc(Category::getSortOrder).orderByAsc(Category::getId);
        List<Category> categories = categoryMapper.selectList(wrapper);
        Set<Long> inUse = new HashSet<>(referenceMapper.selectReferencedCategoryIds());
        return categories.stream()
                .map(category -> toView(category, inUse.contains(category.getId()), List.of()))
                .toList();
    }

    /** 父分类必须是存在、未删除的一级分类（BR-TAX-006 / 40016）。 */
    private void requireLevelOneParent(Long parentId) {
        Category parent = categoryMapper.selectForShare(parentId);
        if (parent == null || parent.getParentId() != null) {
            throw new ApiException(ErrorCode.CATEGORY_DEPTH_EXCEEDED);
        }
    }

    private boolean visible(Category category, CategoryStatus statusFilter) {
        return statusFilter == null || category.getStatus() == statusFilter;
    }

    /**
     * 名称规范化：去首尾空白，1～50 个字符，不允许全空白（BR-TAX-003、api-spec §16-#2）。
     * 唯一性交给数据库（不区分大小写），这里不做「先查后插」。
     */
    private String normalizeName(String rawName) {
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > NAME_MAX_LENGTH) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return name;
    }

    private List<Long> distinctTagIds(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long tagId : tagIds) {
            if (tagId == null) {
                throw new ApiException(ErrorCode.REFERENCE_INVALID);
            }
            distinct.add(tagId);
        }
        return List.copyOf(distinct);
    }

    /**
     * 解析 {@code sort=字段,方向}，默认 {@code name,asc}；字段白名单与方向不合法 → 40018。
     *
     * @return {@code [是否升序, 是否按 name 排序]}
     */
    private boolean[] parseTagSort(String rawSort) {
        String sort = rawSort == null || rawSort.isBlank() ? "name,asc" : rawSort.strip();
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
        }
        String field = parts[0].strip();
        String direction = parts[1].strip().toLowerCase();
        if (!"asc".equals(direction) && !"desc".equals(direction)) {
            throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
        }
        boolean ascending = "asc".equals(direction);
        if ("name".equals(field)) {
            return new boolean[]{ascending, true};
        }
        if ("created_at".equals(field)) {
            return new boolean[]{ascending, false};
        }
        throw new ApiException(ErrorCode.SORT_FIELD_INVALID);
    }

    private CategoryView toView(Category category, boolean inUse, List<CategoryView> children) {
        return new CategoryView(category.getId(), category.getName(), category.getParentId(),
                category.getSortOrder(), category.getStatus(), inUse,
                category.getCreatedAt(), category.getUpdatedAt(), children);
    }

    private TagView toView(Tag tag, boolean inUse) {
        return new TagView(tag.getId(), tag.getName(), inUse, tag.getCreatedAt(), tag.getUpdatedAt());
    }
}
