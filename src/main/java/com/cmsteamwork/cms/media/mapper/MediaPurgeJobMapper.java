package com.cmsteamwork.cms.media.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.media.entity.MediaPurgeJob;
import org.apache.ibatis.annotations.Mapper;

/** 媒体清理失败重试任务 Mapper（表所有者 E）。 */
@Mapper
public interface MediaPurgeJobMapper extends BaseMapper<MediaPurgeJob> {
}
