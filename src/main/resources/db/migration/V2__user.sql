-- ==================== V2__user.sql ====================
-- 所有者：B（status、role_id 两列由 G 的用户管理经 B 的 UserService 写）。
-- 账号（SRS §4.1、BR-ROLE-001、BR-USER-001/002）
-- 一人一角色：role_id 单值非空外键在结构上保证（决策 D1）；
-- 「至少一个启用管理员」由 G 的 Service 校验（BR-ROLE-004）
-- 账号不删除（BR-USER-002），所以 user 没有 deleted 列，应用账号也不授 DELETE
CREATE TABLE `user` (
  id            BIGINT            NOT NULL AUTO_INCREMENT COMMENT '账号 ID',
  username      VARCHAR(32)       CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '规范化登录名：去首尾空白后转小写（api §16-#7）',
  password_hash CHAR(60)          CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'BCrypt 哈希',
  role_id       SMALLINT UNSIGNED NOT NULL COMMENT '唯一角色（BR-ROLE-001）',
  status        VARCHAR(8)        CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED（BR-USER-001）',
  created_at    DATETIME(3)       NOT NULL COMMENT '注册或初始化时间（UTC），MP 自动填充',
  updated_at    DATETIME(3)       NOT NULL COMMENT '最后修改时间（UTC），MP 自动填充',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_username (username),
  KEY idx_user_role (role_id),
  CONSTRAINT fk_user_role FOREIGN KEY (role_id) REFERENCES role (id),
  CONSTRAINT ck_user_username CHECK (username REGEXP '^[a-z0-9_]{3,32}$'),
  CONSTRAINT ck_user_status   CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '账号';

-- 初始管理员种子（SRS §1.4、§4.1.1；arch §2.5：密码以 BCrypt 字面量写入迁移脚本）。
-- 明文口令见 doc/be/b-auth-runbook.md，仅用于测试环境；生产部署必须替换为本库自己的哈希。
-- 之后可通过角色分配（#35）增加管理员（BR-ROLE-005）。
INSERT INTO `user` (username, password_hash, role_id, status, created_at, updated_at)
SELECT 'admin', '$2a$10$3LJRLWE600nkuDEfiZu/dudQGLp/f8PJaNyFqugn0JFvifMOLCJH2', r.id, 'ENABLED', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)
FROM role r WHERE r.code = 'ADMIN';
