package com.cmsteamwork.cms.publicapi;

import com.cmsteamwork.cms.publicapi.dto.PublicCategoryNode;
import com.cmsteamwork.cms.publicapi.dto.PublicCategoryRow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 把「被已发布文章引用的分类行」拼成公开导航的分类树（api-spec §4.7.1、§4.14）。
 *
 * <p>规则（BR-TAX-006/008、决策 D7）：
 * <ul>
 *   <li>只出现<b>启用</b>分类；父分类停用或被删除时整枝不出现；</li>
 *   <li>一级节点本身被引用、或它下面有被引用的子节点时出现——否则子分类页在导航里无处可达
 *       （文章卡片上的分类链接会落到统一 404）；只含被引用子节点的父节点不算「空分类」；</li>
 *   <li>一级按 {@code sort_order}、{@code id} 升序，子节点同样排序；二级的 {@code children} 恒为 {@code []}。</li>
 * </ul>
 *
 * <p>与本类同包的单测直接喂 {@link PublicCategoryRow}，不必启动容器或连库。
 */
final class PublicCategoryTree {

    private static final String ENABLED = "ENABLED";

    private PublicCategoryTree() {
    }

    static List<PublicCategoryNode> build(List<PublicCategoryRow> rows) {
        Map<Long, RootBuilder> roots = new LinkedHashMap<>();
        List<PublicCategoryRow> children = new ArrayList<>();

        for (PublicCategoryRow row : rows) {
            if (row.getParentId() == null) {
                if (ENABLED.equals(row.getStatus())) {
                    roots.computeIfAbsent(row.getId(),
                                    id -> new RootBuilder(row.getId(), row.getName(), row.getSortOrder()))
                            .referenced = true;
                }
            } else if (isVisibleChild(row)) {
                children.add(row);
            }
        }

        for (PublicCategoryRow row : children) {
            roots.computeIfAbsent(row.getParentId(),
                            id -> new RootBuilder(row.getParentId(), row.getParentName(), row.getParentSortOrder()))
                    .children.add(row);
        }

        return roots.values().stream()
                .filter(root -> root.referenced || !root.children.isEmpty())
                .sorted(Comparator.comparingInt(RootBuilder::sortOrder).thenComparingLong(RootBuilder::id))
                .map(RootBuilder::toNode)
                .toList();
    }

    /** 子分类可见的前提：自身启用、父分类存在且启用、父分类未删除、父分类本身是一级分类。 */
    private static boolean isVisibleChild(PublicCategoryRow row) {
        return ENABLED.equals(row.getStatus())
                && ENABLED.equals(row.getParentStatus())
                && (row.getParentDeleted() == null || row.getParentDeleted() == 0L)
                // 第三级属数据异常（BR-TAX-006 最多两级）：宁愿不显示，也不展示一棵契约外的树
                && row.getGrandparentId() == null;
    }

    /** 组装中的一个一级节点：先按 id 收集，最后按 sort_order、id 排序输出。 */
    private static final class RootBuilder {

        private final Long id;
        private final String name;
        private final int sortOrder;
        private final List<PublicCategoryRow> children = new ArrayList<>();
        private boolean referenced;

        private RootBuilder(Long id, String name, Integer sortOrder) {
            this.id = id;
            this.name = name;
            this.sortOrder = sortOrder == null ? 0 : sortOrder;
        }

        private Long id() {
            return id;
        }

        private int sortOrder() {
            return sortOrder;
        }

        private PublicCategoryNode toNode() {
            // 子分类按 sort_order、id 升序（BR-TAX-007）；二级节点 children 恒为 []（BR-TAX-006）
            TreeSet<PublicCategoryRow> ordered = new TreeSet<>(
                    Comparator.comparingInt((PublicCategoryRow r) -> r.getSortOrder() == null ? 0 : r.getSortOrder())
                            .thenComparingLong(PublicCategoryRow::getId));
            ordered.addAll(children);
            List<PublicCategoryNode> childNodes = ordered.stream()
                    .map(row -> new PublicCategoryNode(row.getId(), row.getName(), List.of()))
                    .toList();
            return new PublicCategoryNode(id, name, childNodes);
        }
    }
}
