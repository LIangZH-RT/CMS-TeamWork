package com.cmsteamwork.cms.article.review.dto;

/**
 * 驳回类别字典项（SRS BR-CONTENT-005、api-spec §4.1）。
 *
 * <p>{@code value} 是英文代码（库里与接口里同一套），{@code label} 是中文名；
 * 中文只用于界面展示，不做中英映射。
 */
public record RejectCategoryItem(String value, String label) {
}
