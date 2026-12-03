package com.cmsteamwork.cms.article.query;

import java.time.LocalDateTime;

/**
 * 某篇文章最近一次「提交审核」留痕的只读投影。
 *
 * <p>该行同时承担两个字段：{@code submitted_at}（提交时间）与
 * {@code current_submission_id}（提交轮次标识 = 留痕 ID，SRS §5.6）。
 */
public class ArticleSubmissionRow {

    private Long articleId;
    private Long submissionId;
    private LocalDateTime submittedAt;

    public Long getArticleId() { return articleId; }

    public void setArticleId(Long articleId) { this.articleId = articleId; }

    public Long getSubmissionId() { return submissionId; }

    public void setSubmissionId(Long submissionId) { this.submissionId = submissionId; }

    public LocalDateTime getSubmittedAt() { return submittedAt; }

    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
}
