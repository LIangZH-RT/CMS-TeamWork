-- ==================== R__app_grants.sql ====================
-- 所有者：B。应用数据库账号的权限（schema.md §8 权限条、INV-04、BR-AUDIT-001、BR-OPLOG-005）。
--
-- 这是“留痕只增不改不删”和“账号不可删除”的结构性保证：不靠“我们没写删除接口”，
-- 而靠数据库拒绝对应用账号授予 UPDATE / DELETE。写错代码也删不掉留痕。
--
-- 可重复迁移（R__）：每次启动都会重放，因而必须幂等。
-- 做法是先撤销本 schema 上的全部授权，再按下面清单逐表精确授予，
-- 这样收紧权限不需要手写新的 REVOKE，也不会残留历史授权。
--
-- 三个与 MySQL 行为相关的注意点（在 MySQL 8.0.45 上验证）：
--   1. 必须用 `REVOKE IF EXISTS`：首次执行时应用账号在该 schema 上没有任何授权，
--      不带 IF EXISTS 会报 ERROR 1141（There is no such grant defined for user）。
--   2. 不能写 `FLUSH PRIVILEGES`：它是全局管理权限（RELOAD），迁移账号只有本库权限；
--      GRANT / REVOKE 本身即时生效。
--   3. 不能对“还不存在的表”直接 GRANT。本项目 16 张表由 8 个人按 V1～V11 分批合并，
--      任何时刻这个脚本都会面对“一部分表还没建”的状态；直接 GRANT 会报
--      ERROR 1146（Table doesn't exist），让所有人的应用都起不来。
--      所以每张表都先查 information_schema，存在才授权，不存在就 DO 0 跳过。
--      好处是不用维护：别人合并自己的建表迁移后，下次启动自动被授到正确权限。
--
-- 账号名 / 主机 / schema 名由 FlywayConfig 以占位符传入，不硬编码在脚本里，
-- 换一台机器只改环境变量，不改本文件。

REVOKE IF EXISTS ALL PRIVILEGES ON `${appSchema}`.* FROM '${appUser}'@'${appHost}';

-- 1) RBAC 三表：运行时只读（BR-RBAC-002，改权限 = 新增迁移）
SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'role') > 0,
            'GRANT SELECT ON `${appSchema}`.`role` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'permission') > 0,
            'GRANT SELECT ON `${appSchema}`.`permission` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'role_permission') > 0,
            'GRANT SELECT ON `${appSchema}`.`role_permission` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

-- 2) 字典表：只读（media_format / reject_category / review_standard）
SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'media_format') > 0,
            'GRANT SELECT ON `${appSchema}`.`media_format` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'reject_category') > 0,
            'GRANT SELECT ON `${appSchema}`.`reject_category` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'review_standard') > 0,
            'GRANT SELECT ON `${appSchema}`.`review_standard` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

-- 3) 逻辑删除 / 不可删除的表：不授 DELETE
--    user 不可删除（BR-USER-002）；category / tag / article 只做逻辑删除（BR-DEL-002/007、BR-TAX-009）
SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'user') > 0,
            'GRANT SELECT, INSERT, UPDATE ON `${appSchema}`.`user` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'category') > 0,
            'GRANT SELECT, INSERT, UPDATE ON `${appSchema}`.`category` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'tag') > 0,
            'GRANT SELECT, INSERT, UPDATE ON `${appSchema}`.`tag` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'article') > 0,
            'GRANT SELECT, INSERT, UPDATE ON `${appSchema}`.`article` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

-- 4) 物理删除仍然合法的表：CRUD
SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'login_throttle') > 0,
            'GRANT SELECT, INSERT, UPDATE, DELETE ON `${appSchema}`.`login_throttle` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'article_tag') > 0,
            'GRANT SELECT, INSERT, UPDATE, DELETE ON `${appSchema}`.`article_tag` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'media_file') > 0,
            'GRANT SELECT, INSERT, UPDATE, DELETE ON `${appSchema}`.`media_file` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'media_purge_job') > 0,
            'GRANT SELECT, INSERT, UPDATE, DELETE ON `${appSchema}`.`media_purge_job` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

-- 5) 留痕与操作日志：只增（没有 UPDATE / DELETE）
SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'audit_log') > 0,
            'GRANT SELECT, INSERT ON `${appSchema}`.`audit_log` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;

SET @g = IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '${appSchema}' AND table_name = 'sys_operation_log') > 0,
            'GRANT SELECT, INSERT ON `${appSchema}`.`sys_operation_log` TO ''${appUser}''@''${appHost}''', 'DO 0');
PREPARE s FROM @g; EXECUTE s; DEALLOCATE PREPARE s;
