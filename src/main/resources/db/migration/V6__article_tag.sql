-- ==================== V6__article_tag.sql ====================
-- 所有者：F（taxonomy/，经 TaxonomyService.replaceArticleTags 写）。
-- 【代写说明 2026-11-30，A】同 V4。
-- 依赖：V4（tag）、V5（article）。
--
-- 文章-标签 N:M（BR-TAX-002）；交集筛选用 (tag_id, article_id) 索引（BR-SEARCH-005）。
-- 关联表按 BR-DEL-006 物理删除：文章逻辑删除时同一事务删掉它的关联行（schema.md §9 第 3 条）。
CREATE TABLE article_tag (
  article_id BIGINT NOT NULL,
  tag_id     BIGINT NOT NULL,
  PRIMARY KEY (article_id, tag_id),
  KEY idx_article_tag_tag (tag_id, article_id),
  CONSTRAINT fk_article_tag_article FOREIGN KEY (article_id) REFERENCES article (id),
  CONSTRAINT fk_article_tag_tag     FOREIGN KEY (tag_id)     REFERENCES tag (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '文章-标签关联';
