-- ==================== V5__article.sql ====================
-- 所有者：C（article/）。
-- 【代写说明 2026-11-30，A】同 V4：由 A 按 doc/db/schema.md §4.4 拆分写出，
-- 合入前请 C 核对；status / scheduled_publish_time / published_at 只有 G 的状态机能写（INV-01）。
-- 依赖：V2（author_id → user）、V4（category_id → category）。
--
-- cover_media_id / audio_media_id 的外键在 V11 补（与 media_file 互相引用，见 schema.md §8）。
-- 逻辑删除（BR-DEL-002）：只有从未提交的草稿能删，所以删除标记必然落在 DRAFT 行上（ck_article_deleted）；
-- 「从未提交」要查 audit_log 是否存在（v2 起不再靠外键 RESTRICT，见 schema.md §9 第 3 条）。
CREATE TABLE article (
  id                     BIGINT       NOT NULL AUTO_INCREMENT,
  author_id              BIGINT       NOT NULL COMMENT '归属编辑，创建后不可改（INV-08）',
  category_id            BIGINT       NOT NULL COMMENT '单选必填（BR-TAX-001）',
  title                  VARCHAR(200) NOT NULL COMMENT '不允许全空白，≤ 200（api-spec §16-#3）',
  excerpt                VARCHAR(500) NOT NULL DEFAULT '' COMMENT '未填为空串，不自动截取，≤ 500',
  content                MEDIUMTEXT   NOT NULL COMMENT 'Markdown 原文（INV-06），≤ 1 MiB',
  cover_media_id         BIGINT       NULL COMMENT '当前封面；FK 见 V11；同文章、用途 COVER 由 Service 校验',
  audio_media_id         BIGINT       NULL COMMENT '当前音频；FK 见 V11；同文章、用途 AUDIO 由 Service 校验',
  scheduled_publish_time DATETIME(3)  NULL COMMENT '预定发布时间（UTC），撤回时清空（BR-PUB-009）',
  status                 VARCHAR(16)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'DRAFT' COMMENT '6 个英文代码，与 api-spec §4.1 一致',
  published_at           DATETIME(3)  NULL COMMENT '本次实际发布时间，下架保留（SRS §5.5、INV-07）；受控冗余',
  deleted                BIGINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 或本行 id（BR-DEL-002）',
  created_at             DATETIME(3)  NOT NULL,
  updated_at             DATETIME(3)  NOT NULL COMMENT '内容最后修改时间；状态迁移不改它（schema.md §5）',
  version                INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '乐观锁（MyBatis-Plus @Version，api-spec §16-#11）',
  PRIMARY KEY (id),
  KEY idx_article_author_status (author_id, deleted, status, updated_at),
  KEY idx_article_status_published (status, published_at),
  KEY idx_article_status_schedule (status, scheduled_publish_time),
  KEY idx_article_category (category_id),
  KEY idx_article_cover (cover_media_id),
  KEY idx_article_audio (audio_media_id),
  CONSTRAINT fk_article_author   FOREIGN KEY (author_id)   REFERENCES `user` (id),
  CONSTRAINT fk_article_category FOREIGN KEY (category_id) REFERENCES category (id),
  CONSTRAINT ck_article_status CHECK (status IN ('DRAFT','PENDING_REVIEW','REJECTED','SCHEDULED','PUBLISHED','UNPUBLISHED')),
  CONSTRAINT ck_article_title  CHECK (CHAR_LENGTH(TRIM(title)) > 0),
  CONSTRAINT ck_article_content_size CHECK (OCTET_LENGTH(content) <= 1048576),
  CONSTRAINT ck_article_published CHECK (status NOT IN ('PUBLISHED','UNPUBLISHED') OR published_at IS NOT NULL),
  CONSTRAINT ck_article_scheduled CHECK (status <> 'SCHEDULED' OR scheduled_publish_time IS NOT NULL),
  CONSTRAINT ck_article_deleted   CHECK (deleted = 0 OR (deleted > 0 AND status = 'DRAFT'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '文章';
