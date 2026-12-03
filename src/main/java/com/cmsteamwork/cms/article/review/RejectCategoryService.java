package com.cmsteamwork.cms.article.review;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cmsteamwork.cms.article.review.entity.RejectCategoryEntity;
import com.cmsteamwork.cms.article.review.mapper.RejectCategoryMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 驳回类别字典的读服务（<b>归属 D</b>，表 {@code reject_category}，SRS BR-CONTENT-005）。
 *
 * <p>字典运行时只读：本类只有查询方法，类别由 V8 迁移写入。审核请求里的类别必须属于这 8 类，
 * 否则 {@code 400 40011 REJECT_CATEGORY_INVALID}；判断「质量类问题不得标为违法违规」属于
 * 审核员的业务约束，服务端无法判定（api-spec §7.4 说明）。
 */
@Service
public class RejectCategoryService {

    private final RejectCategoryMapper rejectCategoryMapper;

    public RejectCategoryService(RejectCategoryMapper rejectCategoryMapper) {
        this.rejectCategoryMapper = rejectCategoryMapper;
    }

    /** 按展示顺序返回全部类别（8 行，字典数据，不分页）。 */
    public List<RejectCategoryEntity> listAll() {
        return rejectCategoryMapper.selectList(new LambdaQueryWrapper<RejectCategoryEntity>()
                .orderByAsc(RejectCategoryEntity::getSortOrder));
    }

    /** 类别代码是否存在；null / 空白一律视为不存在（调用方据此返回 40011）。 */
    public boolean exists(String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        return rejectCategoryMapper.selectById(code) != null;
    }
}
