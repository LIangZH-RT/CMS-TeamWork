-- ==================== V1__rbac.sql ====================
-- 所有者：B。RBAC（SRS §4.7、BR-RBAC-001/002）。三张表运行时只读，种子随迁移写入，
-- 本期不提供修改角色权限的接口（决策 D5）。改权限 = 新增迁移，不能在运行时改。
-- 依据：doc/db/schema.md §4.0、§8（V1）；参考 DDL doc/db/schema-reference.sql
CREATE TABLE role (
  id         SMALLINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code       VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '接口输出的角色代码',
  name       VARCHAR(20) NOT NULL COMMENT '中文名',
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (code),
  UNIQUE KEY uk_role_name (name),
  CONSTRAINT ck_role_code CHECK (code IN ('EDITOR', 'ADMIN'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色（本期内置 2 个）';

CREATE TABLE permission (
  id     SMALLINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code   VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '资源:动作，如 review:approve',
  name   VARCHAR(40) NOT NULL COMMENT '中文说明',
  module VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '分组展示',
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_code (code),
  KEY idx_permission_module (module),
  CONSTRAINT ck_permission_code CHECK (code REGEXP '^[a-z-]+(:[a-z-]+)+$')
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '权限点（SRS §4.7）';

CREATE TABLE role_permission (
  role_id       SMALLINT UNSIGNED NOT NULL,
  permission_id SMALLINT UNSIGNED NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  KEY idx_role_permission_permission (permission_id),
  CONSTRAINT fk_role_permission_role       FOREIGN KEY (role_id)       REFERENCES role (id),
  CONSTRAINT fk_role_permission_permission FOREIGN KEY (permission_id) REFERENCES permission (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色-权限 N:M（全键表）';

INSERT INTO role (code, name, created_at) VALUES
  ('EDITOR', '内容编辑', UTC_TIMESTAMP(3)),
  ('ADMIN',  '管理员',   UTC_TIMESTAMP(3));

-- 27 个权限点（SRS §4.7 权限点清单）
INSERT INTO permission (code, name, module) VALUES
  ('article:create'     , '创建文章', 'ARTICLE'),
  ('article:update'     , '编辑文章内容与媒体引用', 'ARTICLE'),
  ('article:delete'     , '删除从未提交的草稿（含批量）', 'ARTICLE'),
  ('article:submit'     , '提交审核', 'ARTICLE'),
  ('article:withdraw'   , '撤回待发布文章', 'ARTICLE'),
  ('article:reschedule' , '改期', 'ARTICLE'),
  ('article:read'       , '读取文章详情、列表、计数', 'ARTICLE'),
  ('article:read:all'   , '可见全部文章（归属闸 ALL 作用域）', 'ARTICLE'),
  ('review:queue'       , '查看审核队列', 'REVIEW'),
  ('review:approve'     , '审核通过（含批量）', 'REVIEW'),
  ('review:reject'      , '驳回', 'REVIEW'),
  ('review:unpublish'   , '下架（含批量）', 'REVIEW'),
  ('audit:read'         , '查看文章留痕', 'AUDIT'),
  ('category:read'      , '查看分类树', 'TAX'),
  ('category:create'    , '创建分类', 'TAX'),
  ('category:update'    , '修改分类、启停、排序', 'TAX'),
  ('category:delete'    , '删除分类', 'TAX'),
  ('tag:read'           , '查看标签', 'TAX'),
  ('tag:create'         , '创建标签', 'TAX'),
  ('tag:update'         , '修改标签', 'TAX'),
  ('tag:delete'         , '删除标签', 'TAX'),
  ('media:upload'       , '上传媒体', 'MEDIA'),
  ('user:read'          , '查看用户列表', 'USER'),
  ('user:status'        , '启用 / 停用账号', 'USER'),
  ('user:assign-role'   , '分配角色', 'USER'),
  ('role:read'          , '查看角色与权限点', 'USER'),
  ('oplog:read'         , '查看系统操作日志', 'OPLOG');

-- EDITOR 14 个、ADMIN 20 个（共 34 行）；与 SRS §4.5 权限矩阵逐项对应
INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id FROM role r JOIN permission p
WHERE (r.code = 'EDITOR' AND p.code IN ('article:create', 'article:update', 'article:delete', 'article:submit',
                   'article:withdraw', 'article:reschedule', 'article:read', 'audit:read',
                   'category:read', 'tag:read', 'tag:create', 'tag:update',
                   'tag:delete', 'media:upload'))
   OR (r.code = 'ADMIN'  AND p.code IN ('article:read', 'article:read:all', 'review:queue', 'review:approve',
                   'review:reject', 'review:unpublish', 'audit:read', 'category:read',
                   'category:create', 'category:update', 'category:delete', 'tag:read',
                   'tag:create', 'tag:update', 'tag:delete', 'user:read',
                   'user:status', 'user:assign-role', 'role:read', 'oplog:read'));
