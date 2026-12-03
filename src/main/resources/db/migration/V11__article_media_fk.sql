-- ==================== V11__article_media_fk.sql ====================
-- 所有者：C（article 表）。
-- 【代写说明 2026-11-30，A】同 V4。
-- 依赖：V5（article.cover_media_id / audio_media_id 两列）、V7（media_file）。
--
-- article 与 media_file 互相引用：media_file.article_id 指向 article（V7），
-- article 的两列指向 media_file，外键只能在两张表都存在后补上。
-- 外键只保证「指向存在的媒体」；同文章、用途匹配由 C/E 的 Service 在同一事务内校验（MEDIA-02）。
--
-- 【删除顺序】逻辑删除文章时（schema.md §9 第 3 条）：两列媒体引用先置 NULL，再删 media_file 行，
-- 否则会撞这两个外键。
ALTER TABLE article
  ADD CONSTRAINT fk_article_cover FOREIGN KEY (cover_media_id) REFERENCES media_file (id),
  ADD CONSTRAINT fk_article_audio FOREIGN KEY (audio_media_id) REFERENCES media_file (id);
