package com.cmsteamwork.cms.article.review.query;

/**
 * 审核队列的一页文章所引用的标签行（只读联表，{@code article_tag} / {@code tag}）。
 *
 * <p>按 {@code articleIds} 一次查出本页全部标签，再在内存里按文章分组——这是本模块的 N+1 落点：
 * 若逐条文章查标签，20 条一页就是 21 次查询。
 */
public class ReviewTagRow {

    private Long articleId;
    private Long id;
    private String name;

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
