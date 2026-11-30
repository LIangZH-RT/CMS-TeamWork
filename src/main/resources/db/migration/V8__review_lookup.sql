-- ==================== V8__review_lookup.sql ====================
-- 所有者：D（article/review、RejectCategoryService、ReviewStandardService）。
-- 【代写说明 2026-11-30，A】同 V4。
-- 依赖：无。
--
-- 驳回类别字典 + 审核标准版本登记。两张表运行时只读（BR-RBAC-002 的同类约定）：
-- 改驳回类别要新增迁移；升级审核标准 = 追加一条只含 INSERT 的迁移（SRS §6.1.1）。
CREATE TABLE reject_category (
  code           VARCHAR(32)      CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'api-spec §4.1 的英文值',
  label          VARCHAR(20)      NOT NULL COMMENT '中文名',
  category_group VARCHAR(10)      CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'COMPLIANCE / QUALITY / OTHER；分组为【建议】，SRS 未规定',
  sort_order     TINYINT UNSIGNED NOT NULL,
  PRIMARY KEY (code),
  UNIQUE KEY uk_reject_category_label (label),
  UNIQUE KEY uk_reject_category_sort (sort_order),
  CONSTRAINT ck_reject_category_group CHECK (category_group IN ('COMPLIANCE', 'QUALITY', 'OTHER'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '驳回类别（固定 8 类，BR-CONTENT-005）';

INSERT INTO reject_category (code, label, category_group, sort_order) VALUES
  ('ILLEGAL',                   '违法违规',             'COMPLIANCE', 1),
  ('AUTHENTICITY_SOURCE',       '真实性／来源',         'COMPLIANCE', 2),
  ('COPYRIGHT_PRIVACY',         '版权／隐私',           'COMPLIANCE', 3),
  ('MINOR_VULGAR_VIOLENCE',     '未成年人／低俗／暴力', 'COMPLIANCE', 4),
  ('DISCRIMINATION_HARASSMENT', '歧视／骚扰／引战',     'COMPLIANCE', 5),
  ('SPAM_MARKETING',            '垃圾／营销',           'QUALITY',    6),
  ('QUALITY_POSITIONING',       '内容质量／博客定位',   'QUALITY',    7),
  ('OTHER',                     '其他',                 'OTHER',      8);

-- 当前版本 = effective_from <= now 的最新一行；#15 只读展示（决策 Q10）。
CREATE TABLE review_standard (
  id             SMALLINT UNSIGNED NOT NULL AUTO_INCREMENT,
  version_code   VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '如 CMS-CONTENT-REVIEW-1.0',
  effective_from DATETIME(3) NOT NULL COMMENT '生效时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_review_standard_version (version_code),
  UNIQUE KEY uk_review_standard_effective (effective_from)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '审核标准版本登记（SRS §6.1.1）';

INSERT INTO review_standard (version_code, effective_from) VALUES ('CMS-CONTENT-REVIEW-1.0', '2026-01-01 00:00:00.000');
