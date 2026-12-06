package com.cmsteamwork.cms.audit.mapper;

import com.cmsteamwork.cms.audit.query.AuditLogRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * #19 留痕查询的只读 Mapper（<b>表所有者 H</b>，只 SELECT）。
 *
 * <p>与写入用的 {@link AuditLogMapper} 分开：本接口没有任何 INSERT / UPDATE / DELETE，
 * 「留痕只增不改不删」在接口层面就成立（INV-04、BR-AUDIT-001）。
 *
 * <p>可见性先由 {@link #selectVisibleArticleId(long)} 判定：该 SQL 读 {@code article}，
 * 由 F 的归属拦截器自动追加 {@code author_id} / {@code status} 条件。
 * 编辑访问他人文章、管理员访问不存在的文章都得到同一结果（查不到 → 404，INV-09）。
 */
// H：#19 的只读查询，先判文章可见性，再查留痕。
@Mapper
public interface AuditLogQueryMapper {

    /**
     * 当前请求者可见的文章 ID。
     *
     * <p>归属拦截器会给这条 SELECT 追加 {@code article.author_id = ?}（编辑）
     * 或 {@code article.status = 'PUBLISHED'}（匿名 / PUBLIC），因此返回 {@code null}
     * 同时覆盖「不存在」与「无权」两种情况。
     *
     * @return 可见时返回文章 ID；不存在、已逻辑删除或不在当前 scope 内返回 {@code null}
     */
    Long selectVisibleArticleId(@Param("articleId") long articleId);

    /** 按操作时间正序（同一时间按 ID 正序）返回该文章全部留痕，不分页（api-spec §8.1）。 */
    List<AuditLogRow> selectByArticle(@Param("articleId") long articleId);
}
