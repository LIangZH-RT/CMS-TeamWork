package com.cmsteamwork.cms.publicapi;

import com.cmsteamwork.cms.publicapi.dto.PublicCategoryNode;
import com.cmsteamwork.cms.publicapi.dto.PublicCategoryRow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公开导航分类树（api-spec v0.3 §4.7.1、§4.14；BR-TAX-006/007/008）。
 *
 * <p>这组规则的共同点是「错了不会报错，只是界面上少一个分类、或多一个不该出现的分类」，
 * 只能靠断言钉住：停用整枝不出现、只被引用的子分类要带出父节点、排序稳定。
 */
class PublicCategoryTreeTest {

    @Test
    @DisplayName("一级按 sort_order、id 升序；子分类挂在父级下并按 sort_order 排")
    void treeOrdering() {
        List<PublicCategoryNode> tree = PublicCategoryTree.build(List.of(
                row(2L, "前端", null, 20, "ENABLED"),
                row(1L, "后端", null, 10, "ENABLED"),
                child(17L, "组件库", 2L, 10, "前端", 20, "ENABLED", 0L),
                child(16L, "Spring", 1L, 10, "后端", 10, "ENABLED", 0L)));

        assertEquals(List.of(1L, 2L), tree.stream().map(PublicCategoryNode::id).toList());
        assertEquals(List.of(16L), tree.get(0).children().stream().map(PublicCategoryNode::id).toList());
        assertEquals(List.of(17L), tree.get(1).children().stream().map(PublicCategoryNode::id).toList());
        assertTrue(tree.get(0).children().get(0).children().isEmpty(), "二级的 children 恒为 []");
    }

    @Test
    @DisplayName("父分类停用时整枝不出现（BR-TAX-008）")
    void disabledParentDropsWholeBranch() {
        List<PublicCategoryNode> tree = PublicCategoryTree.build(List.of(
                child(16L, "Spring", 1L, 10, "后端", 10, "DISABLED", 0L)));

        assertTrue(tree.isEmpty(), "子分类自身启用，但父分类停用 → 父子都不出现");
    }

    @Test
    @DisplayName("父分类已逻辑删除时整枝不出现")
    void deletedParentDropsWholeBranch() {
        List<PublicCategoryNode> tree = PublicCategoryTree.build(List.of(
                child(16L, "Spring", 1L, 10, "后端", 10, "ENABLED", 9L)));

        assertTrue(tree.isEmpty());
    }

    @Test
    @DisplayName("只有被引用的子分类、父分类自身没被引用时，父分类作为容器出现（否则子分类页无路可达）")
    void parentAppearsAsContainerForReferencedChild() {
        List<PublicCategoryNode> tree = PublicCategoryTree.build(List.of(
                child(16L, "Spring", 1L, 10, "后端", 10, "ENABLED", 0L)));

        assertEquals(1, tree.size());
        PublicCategoryNode root = tree.get(0);
        assertEquals(1L, root.id());
        assertEquals("后端", root.name());
        assertEquals(List.of(16L), root.children().stream().map(PublicCategoryNode::id).toList());
    }

    @Test
    @DisplayName("一级节点自身被引用、且子分类也被引用时，两者合并成一棵树（不重复出现）")
    void rootAndChildMergeIntoOneNode() {
        List<PublicCategoryNode> tree = PublicCategoryTree.build(List.of(
                row(1L, "后端", null, 10, "ENABLED"),
                child(16L, "Spring", 1L, 10, "后端", 10, "ENABLED", 0L)));

        assertEquals(1, tree.size());
        assertEquals(List.of(16L), tree.get(0).children().stream().map(PublicCategoryNode::id).toList());
    }

    @Test
    @DisplayName("停用的一级分类不出现；子分类自身停用也不出现")
    void disabledNodesAreHidden() {
        List<PublicCategoryNode> tree = PublicCategoryTree.build(List.of(
                row(18L, "停用示例", null, 90, "DISABLED"),
                child(19L, "停用子类", 1L, 10, "后端", 10, "DISABLED", 0L)));

        assertTrue(tree.isEmpty());
    }

    @Test
    @DisplayName("第三级分类（数据异常）整枝跳过，不输出契约外的树")
    void thirdLevelIsSkipped() {
        PublicCategoryRow grandchild = child(30L, "三级", 16L, 10, "Spring", 10, "ENABLED", 0L);
        grandchild.setGrandparentId(1L);

        assertTrue(PublicCategoryTree.build(List.of(grandchild)).isEmpty());
    }

    private static PublicCategoryRow row(long id, String name, Long parentId, int sortOrder, String status) {
        PublicCategoryRow row = new PublicCategoryRow();
        row.setId(id);
        row.setName(name);
        row.setParentId(parentId);
        row.setSortOrder(sortOrder);
        row.setStatus(status);
        return row;
    }

    private static PublicCategoryRow child(long id, String name, Long parentId, int sortOrder,
                                          String parentName, int parentSortOrder,
                                          String parentStatus, Long parentDeleted) {
        PublicCategoryRow row = row(id, name, parentId, sortOrder, "ENABLED");
        row.setParentName(parentName);
        row.setParentSortOrder(parentSortOrder);
        row.setParentStatus(parentStatus);
        row.setParentDeleted(parentDeleted);
        return row;
    }
}
