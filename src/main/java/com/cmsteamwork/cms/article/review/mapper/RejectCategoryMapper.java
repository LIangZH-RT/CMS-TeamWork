package com.cmsteamwork.cms.article.review.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.article.review.entity.RejectCategoryEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 驳回类别字典 Mapper（<b>表所有者 D</b>）。
 *
 * <p>运行时只读：本接口只继承 {@link BaseMapper}（实际只用 {@code selectList}），
 * 不提供任何写方法；八个类别由 V8 迁移写入。
 */
@Mapper
public interface RejectCategoryMapper extends BaseMapper<RejectCategoryEntity> {
}
