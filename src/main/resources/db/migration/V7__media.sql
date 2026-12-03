-- ==================== V7__media.sql ====================
-- 所有者：E（media/）。实验二「SSM 文件上传与下载」在本项目中的延续（SRS FR-MEDIA-001/005）。
-- 【代写说明 2026-11-30，A】同 V4。
-- 依赖：V5（media_file.article_id → article）。
--
-- 媒体格式字典 + 媒体文件索引 + 文件删除失败重试表。三张表的所有者都是 E。
CREATE TABLE media_format (
  code       VARCHAR(8)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '服务端按魔数判定的真实格式',
  media_kind VARCHAR(5)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'IMAGE / AUDIO',
  mime_type  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '响应 Content-Type',
  extension  VARCHAR(8)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '存储文件扩展名（规范形式）',
  PRIMARY KEY (code),
  UNIQUE KEY uk_media_format_mime (mime_type),
  UNIQUE KEY uk_media_format_ext (extension),
  CONSTRAINT ck_media_format_kind CHECK (media_kind IN ('IMAGE', 'AUDIO'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '媒体格式白名单（BR-MEDIA-002/005）';

-- 8 种格式（SRS §7.2：图片 jpg/jpeg/png/gif/webp，明确排除 svg；音频 mp3/m4a/wav/ogg）。
-- 用途与格式大类是否匹配（封面不能是 MP3）由 E 的上传 Service 校验（MEDIA-01），库里不做复合外键。
INSERT INTO media_format (code, media_kind, mime_type, extension) VALUES
  ('JPEG', 'IMAGE', 'image/jpeg', 'jpg'),
  ('PNG',  'IMAGE', 'image/png',  'png'),
  ('GIF',  'IMAGE', 'image/gif',  'gif'),
  ('WEBP', 'IMAGE', 'image/webp', 'webp'),
  ('MP3',  'AUDIO', 'audio/mpeg', 'mp3'),
  ('M4A',  'AUDIO', 'audio/mp4',  'm4a'),
  ('WAV',  'AUDIO', 'audio/wav',  'wav'),
  ('OGG',  'AUDIO', 'audio/ogg',  'ogg');

-- original_name：上传时的原始文件名，仅用于下载的 Content-Disposition（FR-MEDIA-005），不参与存储路径。
-- linked_at：NULL = 尚未保存进文章引用；未关联满 24 小时由 @Scheduled 清理（BR-MEDIA-004）。
-- 解除引用即删行（BR-DEL-006），所以「已失去全部引用」在查询时命中不到任何行。
CREATE TABLE media_file (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  article_id    BIGINT       NOT NULL COMMENT '唯一归属文章，上传时确定、不可改派（BR-MEDIA-008）',
  media_usage   VARCHAR(12)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'COVER / INLINE_IMAGE / AUDIO；接口字段名 usage',
  format_code   VARCHAR(8)   CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '真实格式 → mime、扩展名',
  storage_key   CHAR(36)     CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '系统生成的 UUID；路径 = {cover|inline|audio}/{key}.{ext}，不存',
  original_name VARCHAR(255) NOT NULL COMMENT '上传时的原始文件名（去路径），下载文件名用（FR-MEDIA-005）',
  size_bytes    INT UNSIGNED NOT NULL,
  linked_at     DATETIME(3)  NULL COMMENT '首次保存进文章引用的时间；NULL = 未关联上传；解除引用即删行',
  created_at    DATETIME(3)  NOT NULL COMMENT '上传时间（24 小时清理起点）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_media_storage_key (storage_key),
  KEY idx_media_article_usage (article_id, media_usage),
  KEY idx_media_unlinked (linked_at, created_at),
  CONSTRAINT fk_media_article FOREIGN KEY (article_id)  REFERENCES article (id),
  CONSTRAINT fk_media_format  FOREIGN KEY (format_code) REFERENCES media_format (code),
  CONSTRAINT ck_media_usage CHECK (media_usage IN ('COVER', 'INLINE_IMAGE', 'AUDIO')),
  CONSTRAINT ck_media_original_name CHECK (CHAR_LENGTH(TRIM(original_name)) > 0),
  CONSTRAINT ck_media_size  CHECK (size_bytes > 0 AND size_bytes <= (CASE media_usage WHEN 'AUDIO' THEN 20971520 ELSE 5242880 END))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '媒体文件索引（不存字节）';

-- 只记「删文件失败」的文件，由 @Scheduled 任务重试；成功或文件已不存在即删行。不做状态机。
CREATE TABLE media_purge_job (
  id              BIGINT            NOT NULL AUTO_INCREMENT,
  storage_path    VARCHAR(64)       CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '待删文件相对路径（源 media_file 行已删除）',
  attempts        SMALLINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '已失败次数',
  last_error      VARCHAR(500)      NULL COMMENT '最近一次失败原因（BR-MEDIA-004「记录」）',
  first_failed_at DATETIME(3)       NOT NULL,
  next_attempt_at DATETIME(3)       NOT NULL COMMENT '下次重试时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_purge_path (storage_path),
  KEY idx_purge_due (next_attempt_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '文件删除失败重试（BR-MEDIA-004、BR-DEL-004）';
