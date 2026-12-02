package com.cmsteamwork.cms.media.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.media.entity.MediaFormat;
import org.apache.ibatis.annotations.Mapper;

/** 媒体格式字典 Mapper（只读，表所有者 E）。 */
@Mapper
public interface MediaFormatMapper extends BaseMapper<MediaFormat> {
}
