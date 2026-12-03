package com.cmsteamwork.cms.article.review.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.article.review.entity.ReviewStandardEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

/**
 * 审核标准版本 Mapper（<b>表所有者 D</b>）。
 *
 * <p>「当前版本」是一次带索引的排序取一行，不是缓存：SRS 要求审核结论记录当时依据的版本，
 * 而版本可以随时通过迁移追加，缓存会让刚升级的标准在旧进程里继续生效（本项目不加缓存，
 * architecture.md §4.3）。
 */
@Mapper
public interface ReviewStandardMapper extends BaseMapper<ReviewStandardEntity> {

    /**
     * 取当前生效的最新版本。
     *
     * <p>{@code effective_from} 存 UTC，{@code now} 也必须是 UTC（由注入的 {@link java.time.Clock} 提供）。
     */
    @Select("""
            SELECT id, version_code, effective_from
              FROM review_standard
             WHERE effective_from <= #{now}
             ORDER BY effective_from DESC, id DESC
             LIMIT 1
            """)
    ReviewStandardEntity selectCurrent(@Param("now") LocalDateTime now);
}
