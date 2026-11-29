-- ==================== V3__login_throttle.sql ====================
-- 所有者：B。登录失败限制（SRS §4.1.2：同一登录名连续 5 次失败锁 15 分钟）
-- 故意不建指向 user 的外键：不存在的登录名也要计数，响应才能与真实账号一致
CREATE TABLE login_throttle (
  username             VARCHAR(32)      CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '规范化登录名，可以是不存在的账号',
  consecutive_failures TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当前连续失败次数；到 5 次时置锁并归零',
  locked_until         DATETIME(3)      NULL COMMENT '锁定截止（UTC）；NULL = 未锁定',
  PRIMARY KEY (username),
  CONSTRAINT ck_throttle_failures CHECK (consecutive_failures BETWEEN 0 AND 4)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '登录失败限制';
