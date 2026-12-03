-- ==================== V9__audit_log.sql ====================
-- 所有者：H（audit/，只经 AuditWriter 写）。
-- 【代写说明 2026-11-30，A】同 V4。
-- 依赖：V2（actor_id → user）、V5（article_id → article）、V8（reject_category_code、review_standard_id）。
--
-- 流程留痕，只增不改不删（BR-AUDIT-001、INV-04）。库里只放 3 条关键条件 CHECK；
-- SRS §6.6 其余「条件必填」规则由 AuditWriter 校验（AUD-01～08，schema.md §6.2）。
-- 与 sys_operation_log 分工（决策 D8）：本表是文章流程的业务事实，与业务同事务；
-- 后者是运维审计，独立事务、尽力写入。
CREATE TABLE audit_log (
  id                    BIGINT       NOT NULL AUTO_INCREMENT,
  article_id            BIGINT       NOT NULL,
  action                VARCHAR(16)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '7 类（SRS §6.6）',
  actor_type            VARCHAR(6)   CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'USER / SYSTEM；受控冗余（BR-AUDIT-004）',
  actor_id              BIGINT       NULL COMMENT 'USER 时为账号 ID；SYSTEM 时为 NULL',
  created_at            DATETIME(3)  NOT NULL COMMENT '服务端操作时间（UTC）',
  reason                VARCHAR(500) NULL COMMENT '驳回意见 / 下架原因；其余 NULL',
  reject_category_code  VARCHAR(32)  CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '仅驳回',
  review_standard_id    SMALLINT UNSIGNED NULL COMMENT '仅审核通过 / 驳回 / 下架',
  published_at          DATETIME(3)  NULL COMMENT '审核通过且立即发布、到期自动发布',
  schedule_from         DATETIME(3)  NULL COMMENT '仅改期：原时间',
  schedule_to           DATETIME(3)  NULL COMMENT '仅改期：新时间',
  related_approval_id   BIGINT       NULL COMMENT '仅到期自动发布：所依据的审核通过留痕',
  related_submission_id BIGINT       NULL COMMENT '仅审核通过 / 驳回：本轮提交审核留痕（= 提交轮次）',
  PRIMARY KEY (id),
  KEY idx_audit_article_action_time (article_id, action, created_at, id),
  KEY idx_audit_article_time (article_id, created_at, id),
  KEY idx_audit_actor (actor_id),
  -- 一次审核通过最多被到期自动发布一次（INV-07）；一轮提交最多一个审核结论（SRS §5.6）
  UNIQUE KEY uk_audit_approval_once (related_approval_id),
  UNIQUE KEY uk_audit_submission_once (related_submission_id),
  CONSTRAINT fk_audit_article         FOREIGN KEY (article_id)            REFERENCES article (id),
  CONSTRAINT fk_audit_actor           FOREIGN KEY (actor_id)              REFERENCES `user` (id),
  CONSTRAINT fk_audit_reject_category FOREIGN KEY (reject_category_code)  REFERENCES reject_category (code),
  CONSTRAINT fk_audit_standard        FOREIGN KEY (review_standard_id)    REFERENCES review_standard (id),
  CONSTRAINT fk_audit_approval        FOREIGN KEY (related_approval_id)   REFERENCES audit_log (id),
  CONSTRAINT fk_audit_submission      FOREIGN KEY (related_submission_id) REFERENCES audit_log (id),
  -- 取值域
  CONSTRAINT ck_audit_action     CHECK (action IN ('SUBMIT','APPROVE','REJECT','UNPUBLISH','WITHDRAW','RESCHEDULE','AUTO_PUBLISH')),
  CONSTRAINT ck_audit_actor_type CHECK (actor_type IN ('USER', 'SYSTEM')),
  -- 关键条件 1：操作人类型与账号咬合，且只有到期自动发布是系统（BR-AUDIT-004）
  CONSTRAINT ck_audit_actor CHECK ((actor_type = 'USER') = (actor_id IS NOT NULL)
                               AND (actor_type = 'SYSTEM') = (action = 'AUTO_PUBLISH')),
  -- 关键条件 2：驳回必须有类别和非空意见（BR-004、BR-CONTENT-005、BR-AUDIT-003）
  CONSTRAINT ck_audit_reject CHECK (action <> 'REJECT'
                                 OR (reject_category_code IS NOT NULL AND reason IS NOT NULL AND TRIM(reason) <> '')),
  -- 关键条件 3：下架必须有非空原因（BR-008、BR-AUDIT-003）
  CONSTRAINT ck_audit_unpublish CHECK (action <> 'UNPUBLISH' OR (reason IS NOT NULL AND TRIM(reason) <> ''))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '流程留痕';
