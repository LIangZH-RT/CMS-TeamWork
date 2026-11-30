-- ==================== V4__taxonomy.sql ====================
-- 所有者：F。分类（两级树、排序、启停、逻辑删除）与标签（扁平的开放集合、逻辑删除）。
-- 依据：doc/db/schema.md §4.3（V4）、SRS BR-TAX-001/003/004/006~009、BR-DEL-002/007。
--
-- 两点容易误解的地方：
--   1. 名称唯一是「全局」的（不分父级），且不区分大小写（utf8mb4_0900_as_ci）；
--      唯一键带 deleted，因此删除后可以重建同名（BR-DEL-007）。
--   2. 数据库不约束「深度 ≤ 2」「父分类未删除」「被引用不能改名/删除」——
--      MySQL 无法用 CHECK 表达跨行规则，这些由 F 的 TaxonomyService 校验（TAX-01/02）。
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
  CONSTRAINT ck_category_name    CHECK (CHAR_LENGTH(name) BETWEEN 1 AND 50 AND name = TRIM(name)),
  CONSTRAINT ck_category_status  CHECK (status IN ('ENABLED', 'DISABLED')),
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
