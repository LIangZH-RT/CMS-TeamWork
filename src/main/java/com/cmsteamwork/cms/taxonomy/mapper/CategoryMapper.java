package com.cmsteamwork.cms.taxonomy.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.common.enums.CategoryStatus;
import com.cmsteamwork.cms.taxonomy.entity.Category;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分类 Mapper（<b>表所有者 F</b>，schema.md §4.3）。
 *
 * <p>手写 SQL 必须自己带 {@code deleted = 0}：MyBatis-Plus 的 {@code @TableLogic}
 * 只改写它自己生成的语句，不覆盖注解 / XML 里的 SQL（SRS X-DEL-01）。
 *
 * <p>{@code FOR UPDATE}（改、删、改父级）与 {@code FOR SHARE}（保存文章时校验）
 * 成对使用，才能满足 BR-TAX-005 的「引用保护与关联保存同一并发一致性约束」
 * （TAX-01 与 TAX-03）。
 */
@Mapper
public interface CategoryMapper extends BaseMapper<Category> {

    /** 改名、改父级、删除前锁住本行（TAX-01）。 */
    @Select("SELECT id, parent_id, name, sort_order, status, created_at, updated_at "
            + "FROM category WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Category selectForUpdate(@Param("id") long id);

    /** 保存文章时锁住所选分类（TAX-03，与删除端的 {@code FOR UPDATE} 互斥）。 */
    @Select("SELECT id, parent_id, name, sort_order, status "
            + "FROM category WHERE id = #{id} AND deleted = 0 FOR SHARE")
    Category selectForShare(@Param("id") long id);

    /** 有未删除子分类时不能删除（BR-TAX-009 / 40908），也不能再挂到别的分类下（BR-TAX-006）。 */
    @Select("SELECT COUNT(*) FROM category WHERE parent_id = #{id} AND deleted = 0")
    long countChildren(@Param("id") long id);

    /**
     * 逻辑删除：{@code deleted = id}（BR-DEL-002/007）。
     *
     * <p>刻意写成显式 UPDATE，而不是依赖 {@code @TableLogic(delval = "id")} 的拼接行为；
     * 查询侧的 {@code deleted = 0} 仍由 {@code @TableLogic} 自动追加。
     */
    @Update("UPDATE category SET deleted = id, updated_at = #{now} WHERE id = #{id} AND deleted = 0")
    int logicDelete(@Param("id") long id, @Param("now") LocalDateTime now);

    /** #38 启停：不受引用保护限制（BR-TAX-008）。 */
    @Update("UPDATE category SET status = #{status}, updated_at = #{now} WHERE id = #{id} AND deleted = 0")
    int updateStatus(@Param("id") long id,
                     @Param("status") CategoryStatus status,
                     @Param("now") LocalDateTime now);

    /**
     * #39 排序：锁住本次要改的全部行并确认它们确实属于该父级。
     *
     * <p>分两条语句（先锁 + 校验、再逐条改）而不是在 UPDATE 的 WHERE 里写
     * {@code parent_id <=> ?}：MyBatis-Plus 的插件链会用 JSqlParser 解析 UPDATE，
     * 而 JSqlParser 5.0 不识别 MySQL 的空安全等号 {@code <=>}（实测
     * {@code ParseException: Encountered unexpected token: "<="}）。
     */
    @Select("<script>"
            + "SELECT id FROM category WHERE deleted = 0 AND id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "<choose>"
            + "  <when test='parentId == null'> AND parent_id IS NULL</when>"
            + "  <otherwise> AND parent_id = #{parentId}</otherwise>"
            + "</choose>"
            + " FOR UPDATE"
            + "</script>")
    List<Long> selectIdsUnderParentForUpdate(@Param("parentId") Long parentId, @Param("ids") List<Long> ids);

    /** #39 排序：按 id 改一行（父级归属已在 {@link #selectIdsUnderParentForUpdate} 校验）。 */
    @Update("UPDATE category SET sort_order = #{sortOrder}, updated_at = #{now} WHERE id = #{id} AND deleted = 0")
    int updateSortOrder(@Param("id") long id,
                        @Param("sortOrder") int sortOrder,
                        @Param("now") LocalDateTime now);

    /**
     * #22 改名与改父级。
     *
     * <p>不用 {@code updateById}：MyBatis-Plus 默认忽略 null 字段，把「二级分类改回一级」
     * （{@code parent_id -> NULL}）会静默失败。
     */
    @Update("UPDATE category SET name = #{name}, parent_id = #{parentId}, updated_at = #{now} "
            + "WHERE id = #{id} AND deleted = 0")
    int updateNameAndParent(@Param("id") long id,
                            @Param("name") String name,
                            @Param("parentId") Long parentId,
                            @Param("now") LocalDateTime now);
}
