-- ==================== V10__sys_operation_log.sql ====================
-- 所有者：H（oplog，@OperationLog 切面写入）。
-- 【代写说明 2026-11-30，A】同 V4。
-- 依赖：V2（operator_id → user，可空）。
--
-- 系统操作日志（SRS §6.7、BR-OPLOG-001~005），独立事务、尽力写入，日志写失败不影响业务。
-- 只增不改不删（BR-OPLOG-005）。不存请求体、密码、登录失败时尝试的登录名（BR-OPLOG-003）；
-- 也不存操作人登录名——它由 operator_id 决定，存了就是传递依赖。
CREATE TABLE sys_operation_log (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  operator_id  BIGINT       NULL COMMENT '操作人；匿名（登录失败、注册）为 NULL',
  module       VARCHAR(16)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'AUTH / ARTICLE / REVIEW / TAX / MEDIA / USER',
  operation    VARCHAR(24)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '如 ARTICLE_DELETE、LOGIN_FAILED',
  target_type  VARCHAR(16)  CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '如 ARTICLE、CATEGORY、USER；由注解 SpEL 取值',
  target_id    BIGINT       NULL COMMENT '目标 ID；批量操作为 NULL',
  http_method  VARCHAR(6)   CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  request_uri  VARCHAR(200) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '不含查询串',
  client_ip    VARCHAR(45)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'IPv6 最长 45',
  success      BOOLEAN      NOT NULL,
  error_code   INT          NULL COMMENT '失败时的业务错误码（api-spec §3.3）；成功为 NULL',
  duration_ms  INT UNSIGNED NOT NULL,
  created_at   DATETIME(3)  NOT NULL,
  PRIMARY KEY (id),
  KEY idx_oplog_time (created_at, id),
  KEY idx_oplog_operator_time (operator_id, created_at),
  KEY idx_oplog_module_time (module, created_at),
  CONSTRAINT fk_oplog_operator FOREIGN KEY (operator_id) REFERENCES `user` (id),
  CONSTRAINT ck_oplog_module    CHECK (module IN ('AUTH', 'ARTICLE', 'REVIEW', 'TAX', 'MEDIA', 'USER')),
  CONSTRAINT ck_oplog_operation CHECK (operation REGEXP '^[A-Z][A-Z_]*$'),
  CONSTRAINT ck_oplog_method    CHECK (http_method IN ('POST', 'PUT', 'PATCH', 'DELETE')),
  CONSTRAINT ck_oplog_target    CHECK (target_id IS NULL OR target_type IS NOT NULL),
  CONSTRAINT ck_oplog_error     CHECK ((success AND error_code IS NULL) OR (NOT success AND error_code IS NOT NULL AND error_code <> 0))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '系统操作日志（运维审计）';
