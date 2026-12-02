package com.cmsteamwork.cms.media.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.media.dto.MediaAccessRow;
import com.cmsteamwork.cms.media.entity.MediaFile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.Collection;

/** 媒体资源记录 Mapper（表所有者 E）。 */
@Mapper
public interface MediaFileMapper extends BaseMapper<MediaFile> {

    /** 访问判权：一条 LEFT JOIN 取出媒体行 + 归属文章的状态 / 作者 / 删除标记。XML 实现。 */
    MediaAccessRow selectAccessRow(@Param("mediaId") Long mediaId);

    /**
     * 把指定媒体标记为“已关联”（仅当仍为 NULL，幂等）。返回受影响行数。
     * 受影响行数为 0 可能是：已关联过（正常），或行已被清理任务删除（需调用方复查）。
     */
    int markLinked(@Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

    /** 仅当某行仍未关联（linked_at IS NULL）时才删除，避免与引用保存竞争误删。XML 实现。 */
    int deleteUnlinkedIfStillNull(@Param("id") Long id);

    /** 删除某篇文章的全部媒体行（文章删除时用，含未关联的孤儿）。XML 实现。 */
    int deleteAllByArticleId(@Param("articleId") Long articleId);
}
