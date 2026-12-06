# H 交付说明：common 横切 / 留痕 / 操作日志

> 范围：`common/` 横切（Jackson、校验器、404 映射已由 M0 骨架落地，本 PR 补齐 H 的正式版）、
> `audit/`（`AuditWriter`、#19、最近驳回 / 下架查询）、`@OperationLog` 切面与 #44。
> 依据：`CMS-SRS.md` v2.6 §6.6 / §6.7、`doc/api/api-spec.md` §8.1 / §8.2 / §4.13 / §4.17、
> `doc/context/architecture.md` §5.6 / §5.7、`doc/context/team-division.md` §2.1 H。

## 1 本 PR 新增 / 修改的文件

| 文件 | 说明 |
|---|---|
| `common/enums/ActorType.java` | 留痕操作人 `USER` / `SYSTEM` |
| `common/enums/OplogModule.java` | 操作日志模块 `AUTH/ARTICLE/REVIEW/TAX/MEDIA/USER` |
| `common/TimeParam.java` | 查询参数时间解析：必须带偏移，转 UTC |
| `common/SortParser.java` | 多字段排序白名单解析，末尾追加 `id` 保证分页稳定 |
| `common/aop/OperationLog.java` | `@OperationLog(module, operation, targetType, targetId)` |
| `common/aop/OperationLogAspect.java` | `@Around`、`@Order(1)`，权限失败也记失败日志 |
| `common/aop/OperationLogWriter.java` | `@Async("operationLogExecutor")` 派发 |
| `common/aop/OperationLogRepository.java` | `@Transactional(REQUIRES_NEW)`，独立事务 INSERT |
| `common/aop/OperationLogAsyncConfig.java` | 命名线程池 `operationLogExecutor` |
| `common/aop/entity/SysOperationLogEntity.java` | `sys_operation_log` 实体 |
| `common/aop/mapper/SysOperationLogMapper.java` | 只继承 `BaseMapper` 的写入 Mapper |
| `audit/AuditRecord.java` | 7 类事件的静态工厂 |
| `audit/AuditWriter.java` | 7 类事件的条件必填校验 + 只增写入 |
| `audit/AuditLogController.java` | #19 `GET /api/articles/{id}/audit-logs` |
| `audit/AuditLogQueryService.java` | #19 可见性 + 留痕查询 |
| `audit/LatestTrailQuery.java` | 最近驳回 / 下架窗口查询 |
| `audit/AuditOperatorIdResolver.java` | 把 `CurrentUserHolder` 适配给 `common/aop/` |
| `system/OperationLogController.java` | #44 `GET /api/admin/operation-logs` |
| `system/OperationLogQueryService.java` | #44 分页查询 |
| `system/OperationLogFilter.java` | #44 参数白名单 |
| `resources/mapper/audit/*.xml` | #19 与最近事件的只读 SQL |
| `resources/mapper/oplog/*.xml` | #44 只读分页 SQL |

**没有修改任何其他成员负责的 Controller / Service / 配置**。`@OperationLog` 的 7 处
`TODO(H)` 标注见 §5，按用户要求由文件所有者在自己的分支补一行注解，H 不越界改别人的文件。

## 2 运行前提（数据库登录只走环境变量）

`application.properties` 里没有任何口令字面量，`DataSourceConfig` 从环境变量读取：

```powershell
$env:CMS_DB_URL      = 'jdbc:mysql://127.0.0.1:3306/cms?...'
$env:CMS_DB_SCHEMA   = 'cms'
$env:CMS_DB_USER     = 'root'
$env:CMS_DB_PASSWORD = '<本机口令>'
```

口令为空时应用启动即失败并提示（这是有意的，避免用空口令连到意外的库）。

## 3 #19 文章留痕

```http
GET /api/articles/104/audit-logs
```

- 权限：`audit:read`（EDITOR / ADMIN 都有）。
- 编辑的 scope 是 `OWNER`：先读 `article` 一行，归属拦截器追加 `author_id` 条件；
  他人文章、逻辑删除的文章、不存在的文章都返回同一个 `404 40400`。
- 管理员 scope 是 `ALL`，可取全部文章。
- 按 `created_at ASC, id ASC` 返回，不分页；`reject_category` 是代码字符串，
  `review_standard_version` 从 `review_standard` 联表取得。

手工验证：

```bash
# 登录后（Cookie + X-XSRF-TOKEN）
curl -i http://localhost/api/articles/104/audit-logs \
  -H 'Cookie: JSESSIONID=...' 
```

## 4 #44 系统操作日志

```http
GET /api/admin/operation-logs?page=1&page_size=20&module=ARTICLE&success=false&sort=created_at,desc
```

- 权限：`oplog:read`（仅 ADMIN；编辑得到 404）。
- 参数：`page`、`page_size`、`operator_id`、`module`、`success`、`from`、`to`、`sort`。
- `from` / `to` 左闭右开，时间必须带偏移；`sort` 只允许 `created_at,asc|desc`。
- 返回分页对象 `{items, page, page_size, total}`；`operator` 在匿名操作为 `null`。
- 只读，不提供修改或删除日志的接口（BR-OPLOG-005）。

## 5 `@OperationLog` 注解补全清单（7 处，非 H 文件）

| 文件 | 方法 | 建议注解 |
|---|---|---|
| `article/ArticleController` | `create` | `@OperationLog(module="ARTICLE", operation="ARTICLE_CREATE", targetType="ARTICLE", targetId="#result.data().id()")` |
| `article/ArticleController` | `update` | `@OperationLog(module="ARTICLE", operation="ARTICLE_UPDATE", targetType="ARTICLE", targetId="#id")` |
| `article/ArticleController` | `delete` | `@OperationLog(module="ARTICLE", operation="ARTICLE_DELETE", targetType="ARTICLE", targetId="#id")` |
| `article/ArticleController` | `batchDelete` | `@OperationLog(module="ARTICLE", operation="ARTICLE_BATCH_DELETE")` |
| `article/review/ReviewController` | 5 个写接口 | `module="REVIEW"`，`operation` 分别 `REVIEW_APPROVE` / `REVIEW_REJECT` / `REVIEW_UNPUBLISH` / `REVIEW_BATCH_APPROVE` / `REVIEW_BATCH_UNPUBLISH`；单条带 `targetType="ARTICLE", targetId="#id"`，批量不带 |
| `auth/AuthController` | `login` | `@OperationLog(module="AUTH", operation="LOGIN")` |
| `auth/AuthController` | `logout` | `@OperationLog(module="AUTH", operation="LOGOUT")` |
| `media/MediaController` | `upload` | `@OperationLog(module="MEDIA", operation="MEDIA_UPLOAD", targetType="ARTICLE", targetId="#id")` |

登录成功时切面从返回体 `user.id` 取操作人；登录失败为匿名，且**不记录尝试的登录名**
（BR-OPLOG-003）。注册（#2）如需记录，建议 `module="AUTH", operation="REGISTER"`，操作人为 `null`。

## 6 规则对照

| 规则 | 落点 |
|---|---|
| BR-AUDIT-001 / INV-04 | `AuditWriter` 与两个 Mapper 无 update / delete |
| BR-AUDIT-003 | `AuditWriter#requireReason`、数据库 3 条 CHECK |
| BR-AUDIT-004 | `ActorType` + `AuditWriter#requireActor` |
| BR-AUDIT-005 | `related_submission_id` 必须是同一篇文章的本轮 SUBMIT |
| BR-OPLOG-001 | 只记写请求；401/403/绑定失败/不存在路径不进切面 |
| BR-OPLOG-002 | `OperationLogRecord` 字段与 `sys_operation_log` 一一对应 |
| BR-OPLOG-003 | 切面不读请求体、不读登录名 |
| BR-OPLOG-004 | 异步 + `REQUIRES_NEW`，写入失败只记应用日志 |
| BR-OPLOG-005 | #44 只读分页；本表无 update / delete |

## 7 验证记录

提交前已执行：

```bash
mvn -q test
```

通过：2 条接口契约检查 + 3 条归属拦截器测试（与主干基线一致）。
新增路由 `GET /api/articles/{id}/audit-logs`、`GET /api/admin/operation-logs`
已在 `openapi.yaml` 中声明，契约检查通过。
