-- ==================== V4__taxonomy.sql ====================
-- 所有者：F（taxonomy/）。
-- 【代写说明 2026-11-30，A】为解冻 M1，本脚本由 A 按 doc/db/schema.md §4.3 与
-- doc/db/schema-reference.sql 拆分写出；表结构、索引、约束在合入前请 F 逐条核对，
-- 合入后本文件即为 F 的迁移，后续变更只能追加新迁移（team-division.md §1.3 第 4 条）。
-- 依赖：无。
--
-- 分类（封闭的层级集合，≤ 2 级）与标签（开放集合、扁平）。
-- 名称规则（api-spec §16-#2）：去首尾空白，1~50 字符，同类内不区分大小写唯一（utf8mb4_0900_as_ci）。
-- 逻辑删除（BR-TAX-009、BR-DEL-002）：deleted = 0 未删除；删除时写入本行 id（@TableLogic(value = "0", delval = "id")）。
-- 唯一键 (name, deleted) 让删除后可以重建同名（BR-DEL-007）。
-- MySQL 不允许 CHECK 引用 AUTO_INCREMENT 列，所以「deleted ∈ {0, id}」「parent_id <> id」「深度 ≤ 2」
-- 由 F 的 Service 校验（schema.md §6.3、TAX-01）。
CREATE TABLE category (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  parent_id  BIGINT      NULL COMMENT '父分类；NULL = 一级分类；只能挂在一级分类下（BR-TAX-006）',
  name       VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL COMMENT '去首尾空白后 1~50 字符',
  sort_order INT         NOT NULL DEFAULT 0 COMMENT '同级升序，相同按 id（BR-TAX-007）',
  status     VARCHAR(8)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED（BR-TAX-008）',
  deleted    BIGINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 或本行 id（BR-TAX-009）',
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_category_name (name, deleted),
  KEY idx_category_parent_sort (parent_id, sort_order, id),
  CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES category (id),
  CONSTRAINT ck_category_name   CHECK (CHAR_LENGTH(name) BETWEEN 1 AND 50 AND name = TRIM(name)),
  CONSTRAINT ck_category_status CHECK (status IN ('ENABLED', 'DISABLED')),
  CONSTRAINT ck_category_deleted CHECK (deleted >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '分类（BR-TAX-003、BR-TAX-006~009）';

CREATE TABLE tag (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  name       VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL COMMENT '同 category.name',
  deleted    BIGINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 或本行 id',
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tag_name (name, deleted),
  CONSTRAINT ck_tag_name    CHECK (CHAR_LENGTH(name) BETWEEN 1 AND 50 AND name = TRIM(name)),
  CONSTRAINT ck_tag_deleted CHECK (deleted >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '标签（BR-TAX-003、BR-SEARCH-006）';
