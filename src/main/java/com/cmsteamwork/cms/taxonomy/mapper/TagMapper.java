package com.cmsteamwork.cms.taxonomy.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.taxonomy.entity.Tag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 标签 Mapper（<b>表所有者 F</b>，schema.md §4.3）。
 */
@Mapper
public interface TagMapper extends BaseMapper<Tag> {

    /** 改名、删除前锁住本行（TAX-01）。 */
    @Select("SELECT id, name, created_at, updated_at FROM tag WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Tag selectForUpdate(@Param("id") long id);

    /**
     * 保存文章时 {@code FOR SHARE} 锁住并校验所选标签（TAX-03）。
     * 返回的条数与去重后的入参条数不一致 → 40008。
     */
    @Select("<script>"
            + "SELECT id FROM tag WHERE deleted = 0 AND id IN "
            + "<foreach collection='tagIds' item='tagId' open='(' separator=',' close=')'>#{tagId}</foreach>"
            + " FOR SHARE"
            + "</script>")
    List<Long> selectIdsForShare(@Param("tagIds") List<Long> tagIds);

    /** 逻辑删除：{@code deleted = id}（BR-DEL-002/007）。 */
    @Update("UPDATE tag SET deleted = id, updated_at = #{now} WHERE id = #{id} AND deleted = 0")
    int logicDelete(@Param("id") long id, @Param("now") LocalDateTime now);

    /** 改名（撞唯一键由 Service 映射为 40906）。 */
    @Update("UPDATE tag SET name = #{name}, updated_at = #{now} WHERE id = #{id} AND deleted = 0")
    int updateName(@Param("id") long id, @Param("name") String name, @Param("now") LocalDateTime now);
}
