# H 开发过程记录（真实时间）

> 说明：本文按实际提交时间与工作内容记录，不修改 Git 历史，也不把日期改成“看起来更好看”的样子。
> 前期以需求文档阅读、分工确认、环境准备为主，代码提交集中在 12.5～12.6；12.7 做报告、接口冒烟与收尾。

## 1 时间线

| 日期 | 工作内容 | 产出 |
|---|---|---|
| 11.23～12.04 | 项目立项、SRS/api-spec/architecture/schema 阅读、H 分工确认、JDK/Maven/MySQL/Tomcat 环境准备 | 无代码提交；确认 H 的范围是 common、audit、@OperationLog、#19、#44 |
| 12.05 | `common` 枚举、时间/排序解析、`@OperationLog` 注解、操作日志切面、异步写入、`AuditWriter` 七类事件、#19、#44 | 10 个 feat 提交；`mvn test` / `package` 通过；`/api/health` 200 |
| 12.06 | 交付说明、IDEA/数据库 runbook、数据库冒烟脚本、H 代码注释 | 3 个 docs/test 提交；`h-db-smoke.ps1` PASS（17 表、v11、admin=1） |
| 12.07 | 课设报告、接口冒烟脚本、PR #31 复核与 PR #34 过程记录 | 71 页报告；`h-api-smoke.ps1` 5/5 通过；PR #34 记录后续过程提交 |

## 2 实际提交

```text
f462365  feat(common): 新增操作人类型与日志模块枚举
7fef1f1  feat(common): 新增查询时间与排序白名单解析
83ef33e  feat(oplog): 定义操作日志注解与写入模型
14d5d54  feat(oplog): 新增操作日志实体与独立事务写入
a70204d  feat(oplog): 实现操作日志切面与当前用户适配
2aa4b64  feat(audit): 扩展留痕写入器覆盖七类事件
6380aa4  feat(audit): 实现文章留痕查询接口
27cd10e  feat(audit): 新增最近驳回与下架窗口查询
75f8bad  feat(oplog): 实现系统操作日志查询接口
4553430  docs(audit): 补充留痕与操作日志交付说明
f0c0373  docs(be): 补充 IDEA 运行与数据库面板配置说明
64e93bb  test(db): 新增数据库连通性冒烟脚本
e7d14b0  docs: 给 H 负责的模块补充中文注释
413cb39  docs(be): 新增 H 的真实开发过程记录
b9df39e  test(be): 新增 H 的接口冒烟脚本
```

PR：#31（已合并）包含前 13 个提交；#34 记录后续过程提交，base `main`，head `feat/be-h-audit-oplog`。

## 3 关键问题与处理

| 问题 | 处理 |
|---|---|
| 权限失败时日志切面不执行 | 日志切面 `@Order(1)` 放在权限切面 `@Order(2)` 之外，`finally` 写失败日志 |
| `@Async` 与 `@Transactional` 同方法导致事务边界不确定 | 拆成 `OperationLogWriter`（异步）与 `OperationLogRepository`（`REQUIRES_NEW`）两个 Bean |
| 归属拦截器拒绝含 `article` 的 `FROM` 派生表 | 窗口查询改用 CTE，外层 `FROM` 是 CTE 名 |
| 404 只处理业务异常不够 | 补 `NoHandlerFoundException`、`NoResourceFoundException`、请求体解析、参数校验、上传超限 |
| `BaseMapper` 会带出 update/delete | 手写 `@Insert`，只保留 insert/select |
| 排序/时间参数容易出错 | `SortParser` 白名单 + `TimeParam` 强制偏移，非法直接 400 |
| PowerShell 5.1 读中文脚本乱码 | `h-db-smoke.ps1` / `h-api-smoke.ps1` 保持 ASCII |

## 4 验证记录

```text
mvn -q test                         PASS
mvn -q -DskipTests package          PASS
GET /api/health                     200, database=UP
POST /api/auth/login                admin 登录 200
GET /api/admin/operation-logs       200, 分页结构正确
GET /api/articles/1/audit-logs      404, 与“不存在/他人文章”一致
scripts/verify/h-db-smoke.ps1       PASS, tables=17, flyway=v11, admin=1
GitHub Actions contract             success
```

## 5 后续

1. 由各接口负责人在写接口上补 `@OperationLog`，让 `sys_operation_log` 有真实数据。
2. M5 补 #19/#44 的接口级测试与 `AuditWriter` 七类事件单测。
3. 前端 `admin/operation-logs` 页面与 #44 联调。
4. 继续按真实工作日期提交，不再把多个提交挤在同一天的“补记录”里。
