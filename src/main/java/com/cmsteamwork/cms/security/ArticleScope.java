package com.cmsteamwork.cms.security;

/**
 * 文章读路径的可见范围（<b>归属 F</b>，architecture.md §5.3、SRS BR-ISO-001～004）。
 *
 * <p>三个取值与 arch §5.3 的表格一一对应：
 * <ul>
 *   <li>{@link #PUBLIC}：只看得见 {@code status = 'PUBLISHED'} 的文章（公开接口与匿名请求）；</li>
 *   <li>{@link #ALL}：不追加归属条件（持有 {@code article:read:all} 的管理员）；</li>
 *   <li>{@link #OWNER}：只看得见 {@code author_id = 当前用户} 的文章（内容编辑）。</li>
 * </ul>
 *
 * <p><b>本类型不能由 Controller / Service 构造后写入上下文</b>：
 * {@link ArticleScopeContext#set(ArticleScope)} 是包级私有，只有
 * {@link ArticleScopeBinder} 能调用。这就是「scope 只有一个设置点」的结构保证。
 */
public record ArticleScope(Kind kind, Long ownerId) {

    public enum Kind {
        PUBLIC,
        ALL,
        OWNER
    }

    public static final ArticleScope PUBLIC = new ArticleScope(Kind.PUBLIC, null);
    public static final ArticleScope ALL = new ArticleScope(Kind.ALL, null);

    public ArticleScope {
        if (kind == Kind.OWNER && ownerId == null) {
            throw new IllegalArgumentException("OWNER scope 必须带 userId");
        }
        if (kind != Kind.OWNER && ownerId != null) {
            throw new IllegalArgumentException("只有 OWNER scope 可以带 userId");
        }
    }

    public static ArticleScope owner(long userId) {
        return new ArticleScope(Kind.OWNER, userId);
    }

    /** 是否需要在读 {@code article} 时追加条件。 */
    public boolean filtersArticle() {
        return kind != Kind.ALL;
    }

    public boolean isPublic() {
        return kind == Kind.PUBLIC;
    }
}
