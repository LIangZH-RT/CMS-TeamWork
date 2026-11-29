# B 组交付说明：M0 工程骨架 + 认证 + RBAC + 权限切面

> 对应分工：`doc/context/team-division.md` §0、§2.1「B」、§2.4。
> 依据文档：`CMS-SRS.md` v2.6、`doc/context/architecture.md`、`doc/api/api-spec.md` v0.2、`doc/db/schema.md` v2。
> 本文只解释**怎么用、为什么这么写**，不重复需求原文。

---

## 1 交付范围

| 类别 | 内容 | 位置 |
|---|---|---|
| 工程骨架 | `pom.xml`（`war`、Spring 6.2.19、MyBatis-Plus 3.5.9、Flyway 11、HikariCP、`spring-security-crypto`，**无 `spring-boot-*` / `spring-security-web`**） | `pom.xml` |
| 启动入口 | 单一 `DispatcherServlet` + `AnnotationConfigWebApplicationContext`，无 `main` 方法、无 `ContextLoaderListener` | `src/main/webapp/WEB-INF/web.xml` |
| 会话 / Cookie | 空闲 30 分钟、`HttpOnly`、`Max-Age=43200`、`SameSite=Lax` | `WEB-INF/web.xml` + `META-INF/context.xml` |
| 配置类 | `AppConfig`、`DataSourceConfig`、`MybatisPlusConfig`、`FlywayConfig`、`WebMvcConfig`、`AopConfig`、`SchedulingConfig`、`ClockConfig`、`SecurityBeansConfig` | `com.cmsteamwork.cms.config` |
| 迁移 | `V1__rbac.sql`、`V2__user.sql`、`V3__login_throttle.sql` | `src/main/resources/db/migration` |
| 认证接口 | #1 `GET /api/auth/csrf`、#2 `POST /api/auth/register`、#3 `POST /api/auth/login`、#4 `POST /api/auth/logout`、#5 `GET /api/auth/me` | `com.cmsteamwork.cms.auth` |
| 拦截器 | `AuthInterceptor`（401）、`CsrfInterceptor`（403） | `com.cmsteamwork.cms.auth` |
| RBAC 与权限闸 | `@RequiresPermission`、`PermissionAspect`（`@Order(2)`）、`PermissionCoverageChecker`、`PermissionService`、`AuthzWhitelist` | `com.cmsteamwork.cms.security` |
| 表（5 张，所有者 B） | `role`、`permission`、`role_permission`、`user`、`login_throttle` | 见 §2 |
| M0 冒烟 | `GET /api/health`（**临时**，进入 M1 前删除） | `config/HealthController` |

**以下是占位实现，归属别人**，H 的 PR 合并后以 H 的版本为准，不要在这些文件上做自己的业务：

- `com.cmsteamwork.cms.common.*`（统一响应体、错误码、全局异常、共享枚举）→ **H**
- `config/JacksonConfig.java`（Jackson 装配）→ **H**（B 只放了一个能跑的最小实现）
- `common/enums/*`（`Role`、`AccountStatus`、`PermissionCode`）→ **H**

**以下是 B 只留挂载点、不实现的**：

| 事项 | 归属 | B 做了什么 |
|---|---|---|
| 归属 scope 与 `ArticleOwnershipInterceptor` | F | `WebMvcConfig` 里留了 `order(2)` 的注册位置（注释形式）；`MybatisPlusConfig` 里留了插件链挂载点 |
| `@OperationLog` 与操作日志切面 | H | `AuthController` 上标了 TODO，等注解定义合入后补 |
| 用户管理 #33～#35、角色权限只读 #36/#37 | G | `user` 表的写操作留了 `UserService` 的口子（见 §8） |

---

## 2 数据库到底怎么"同步"

这一节专门回答"多人共用一个数据库、表会共用，到底怎么同步"。

### 2.1 结论先说

**没有共享的远程数据库，也不需要任何人手工"同步表结构"。**
仓库里的 `src/main/resources/db/migration/*.sql` 是唯一的表结构真源；每个人本地跑自己的 MySQL，
应用启动时 Flyway 自动把本地库迁移到"当前仓库代码对应的结构"。

```
        git 仓库（唯一真源）                         每台开发机（各一份数据）
┌───────────────────────────────┐            ┌───────────────────────────────┐
│ V1__rbac.sql        (B)       │            │  MySQL 8  数据库 cms          │
│ V2__user.sql        (B)       │  启动时    │  ├─ flyway_schema_history     │
│ V3__login_throttle  (B)       │ ─────────► │  │  记录了"哪些版本已经执行过" │
│ V4__taxonomy.sql    (F)       │  Flyway    │  └─ role / permission / user… │
│ …                             │  migrate() │                               │
│ V11__article_media_fk (C)     │            │  已执行的不重跑，新增的补跑    │
└───────────────────────────────┘            └───────────────────────────────┘
```

### 2.2 为什么不是"大家连同一个数据库"

- 一个共享库意味着任何人执行一条 `DROP`、或者本地调试写脏了数据，全体成员一起停摆；
- 更关键的是**验收要求归属隔离与权限可被测试证明**（INV-02、INV-04）。如果大家都用 root 连同一个库，
  "应用账号没有 DELETE 权限"这条根本证明不了——谁都能绕过应用直接删；
- Flyway 的存在让"结构同步"变成自动化的事，不需要共享库。

所以：**表结构靠 git 同步，数据各管各的。**

### 2.3 表会共用，怎么避免互相破坏

| 机制 | 做法 |
|---|---|
| 一张表只有一个所有者 | `article` 归 C、`category`/`tag` 归 F、`media_*` 归 E、`audit_log` 归 H……B 拥有 `role`/`permission`/`role_permission`/`user`/`login_throttle` |
| 别人要写我的表 | 只能调我的 Service，不能自己写 Mapper（`team-division.md` §3.5 第 1 条） |
| 别人要改我的表结构 | 先提需求，由**所有者**在自己的 PR 里加迁移并同步改 `schema.md`；**不得在别人的表上写 `ALTER`** |
| 迁移号冲突 | 合并前撞号，由**后合并的一方**改号；只允许改未合并的迁移 |
| 已合并的迁移 | **永不修改**，只能追加新的 `V<下一个空号>__*.sql`（否则 Flyway 校验和不匹配，所有人启动失败） |

### 2.4 我本地库"脏了"怎么办

不需要手工修表。直接丢掉库重放，最快也最安全：

```sql
-- 用 root 执行
DROP DATABASE cms;
CREATE DATABASE cms DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

然后重启 Tomcat，Flyway 会从 `V1` 一路重放到最新。**这也是验收 DoD 第 2 条要求的：
在一个空库上 Flyway 能一路迁移成功，没有手工修补。**

若只是某次实验想回到干净状态，也可以在 `flyway_schema_history` 里删掉最后一行再重启（不推荐，
容易和代码状态不一致；优先用 drop + 重放）。

### 2.5 一个库、一个账号（2026-11-29 简化）

本机开发库由**同一个账号**（通常是 `root`）既跑迁移又跑应用：Flyway 与业务代码共用一个连接池、一组账号口令。

早前的版本是「`cms_migrate` 迁移账号 + `cms_app` 应用账号 + `R__app_grants.sql` 精确授权」，
用数据库权限把「留痕只增、RBAC 运行时只读、逻辑删除表没有 DELETE」变成结构性事实。这次去掉了，理由是：
本项目没有公共库，每个人在自己机器上开发，本来用的就是 root；这层隔离带不来收益，
却要维护两套账号 + 一个授权脚本（而且那个脚本还得处理"别人的表还没合并"的情况）。

**代价必须说清楚**：那三条约束不再由数据库兜底，改由 **Service 层**保证——

- `audit/` 包不提供 update / delete 方法，留痕只写不改（INV-04）；
- `role` / `permission` / `role_permission` 只有读接口，运行期改不了权限（BR-RBAC-002）；
- `user` 不删除；`category` / `tag` / `article` 只做逻辑删除（BR-USER-002、BR-DEL-002）。

按评审意见，这次偏离要记进 `doc/context/architecture.md` 与 `doc/context/progress-tracker.md`。
这两份文档由 A 维护，截至本次提交 `progress-tracker.md` 仍在描述 `R__app_grants`，**这条记录还欠着**，需要 A 补一条决策；B 不去改这两份文件。

### 2.6 口令为什么必须走环境变量

`application.properties` 里只有占位符：

```properties
cms.db.password=${CMS_DB_PASSWORD:}
```

Spring 的 `Environment` 解析顺序是 JVM 系统属性 → **系统环境变量** → `application.properties`，
所以真实口令只存在于环境变量里，仓库里没有、`.properties` 里没有、日志里也不打印。
`DataSourceConfig` 在口令为空时**直接启动失败**并提示去设环境变量，避免"空口令连上了一个意外的库"。

> 如果你把口令写进 `application.properties` 再提交，等于把数据库口令公开在 GitHub 上——
> 这是本项目唯一一条与"能不能跑起来"无关但必须遵守的红线。

---

## 3 本机一次性配置

### 3.1 需要哪些环境变量

| 变量 | 说明 | 示例 |
|---|---|---|
| `CMS_DB_URL` | JDBC 连接串 | `jdbc:mysql://127.0.0.1:3306/cms?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC` |
| `CMS_DB_SCHEMA` | 库名 | `cms` |
| `CMS_DB_USER` / `CMS_DB_PASSWORD` | 数据库账号（本地可用 root） | `root` / 你自己的口令 |
| `CMS_STORAGE_ROOT` | 媒体落盘根（E 用） | `./storage` |

### 3.2 用脚本一次做完

```powershell
# 在仓库根目录；会读 CMS_MYSQL_ROOT_PASSWORD，没设就交互式输入
$env:CMS_MYSQL_ROOT_PASSWORD = '<你的 MySQL root 口令>'
powershell -ExecutionPolicy Bypass -File scripts/mysql/bootstrap-db.ps1
```

脚本做两件事：建库 → 把 §3.1 那四个变量写进**用户级**系统环境变量。它不把口令写进任何文件。

> 注意：脚本跑完后**必须重开 IDE / 命令行窗口**，已经打开的进程读不到新的环境变量。

### 3.3 手工做（不想用脚本时）

```sql
CREATE DATABASE IF NOT EXISTS cms DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

然后设 §3.1 的四个环境变量（账号就是你本地那个，口令与它一致）。不需要建额外的账号，
也不需要手工授权——迁移与业务用同一个账号。

---

## 4 打包与部署

```powershell
$env:JAVA_HOME = 'D:\soft\java\jdk21'      # JDK 21
cd D:\1\CMS-B\CMS-TeamWork
mvn -B '-Dmaven.test.skip=true' clean package
# 产物：target\ROOT.war
```

部署到 Tomcat 10.1（**ROOT 上下文**，即接口就是同源的 `/api/**`）：

```powershell
$tc = 'D:\1\apache-tomcat-10.1.52-windows-x64\apache-tomcat-10.1.52'
# 先清掉旧的 ROOT 应用，否则会被同名目录覆盖不干净
Remove-Item "$tc\webapps\ROOT" -Recurse -Force -ErrorAction SilentlyContinue
Copy-Item target\ROOT.war "$tc\webapps\ROOT.war" -Force
& "$tc\bin\catalina.bat" run
```

`pom.xml` 的 `<finalName>ROOT</finalName>` 让包名就是 `ROOT.war`，部署后上下文路径是 `"/"`，
所以接口地址**不带前缀**：`http://127.0.0.1:8080/api/...`，与 api-spec 和前端同源代理的约定一致。

> 早前的版本用过 `<finalName>cms</finalName>`，那样地址要多一个 `/cms` 前缀，
> 前端代理和契约都得跟着加，没必要，已改掉。若你在 IDEA 里跑 artifact，
> 它的上下文名是 `CMS_war_exploded`，那不是本项目的约定，验证脚本请用 `-BaseUrl` 指过去。

启动日志里应当能看到两段关键输出：

```
Flyway … Migrating schema `cms` to version "1 - rbac"
Flyway … Successfully applied 3 migrations …
权限覆盖检查通过：声明权限点的映射 N 个，白名单例外 6 个
```

第二行来自 `PermissionCoverageChecker`。**如果它没有出现，说明权限闸可能没生效**——这是故意的：
漏配 AOP 时宁可启动失败，也不要"看起来有权限校验其实没有"（`team-division.md` R18）。

---

## 5 接口一览（#1～#5）

| # | 方法 路径 | 认证 | CSRF | 说明 |
|---|---|---|---|---|
| 1 | `GET /api/auth/csrf` | 匿名 | 否 | 下发会话绑定令牌；无会话时建匿名会话 |
| 2 | `POST /api/auth/register` | 匿名 | **是** | 只能创建 `EDITOR`；成功 201；不建立会话 |
| 3 | `POST /api/auth/login` | 匿名 | 否 | 成功 200 并**更换会话标识**；失败统一 401 `40101` |
| 4 | `POST /api/auth/logout` | 已登录 | **是** | 只销毁当前会话 |
| 5 | `GET /api/auth/me` | 已登录 | 否 | 角色、账号状态、权限点清单（按代码升序） |

权限点对应（api-spec §3.4）：#1/#2/#3 属匿名白名单，#4/#5 属"已登录、不需要权限点"白名单。
两者都登记在 `AuthzWhitelist`，所以启动检查不会把它们当漏声明处理。

---

## 6 手工验证记录

`team-division.md` §3.7 要求每个 PR 附手工验证记录。本节就是 B 的记录，**可复现**：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/verify/auth-smoke.ps1
```

### 6.1 接口与安全基线（18/18 通过）

运行环境：Windows + JDK 21.0.10 + Tomcat 10.1.52 + MySQL 8.0.45，`http://127.0.0.1:8080/cms`。

```
[PASS] A  anonymous CSRF token issued                    http=200 code=0
[PASS] B  register without CSRF header                   http=403 code=40300
[PASS] C  register with padded username -> 201           http=201 code=0   username normalised to lower-case/trimmed
[PASS] D  register with extra role field                 http=400 code=40001
[PASS] E  register with 2-char username                  http=400 code=40002
[PASS] F  register with 7-char password                  http=400 code=40003
[PASS] G  duplicate register (upper case)                http=409 code=40905 case-insensitive uniqueness
[PASS] H  login with wrong password                      http=401 code=40101
[PASS] I  login with correct password                    http=200 code=0   role=EDITOR
[PASS] J  GET /me without session                        http=401 code=40100
[PASS] K  GET /me with editor session                    http=200 code=0   permissions=14 (expected 14)
[PASS] L  logout without CSRF header                     http=403 code=40300
[PASS] M  logout with rotated token                      http=200 code=0
[PASS] N  GET /me after logout                           http=401 code=40100 old session id refused
[PASS] O  admin login + GET /me                          http=200 code=0   permissions=20 (expected 20)
[PASS] P  5 failures then still refused                  http=401 code=40101 lock window 15 minutes
[PASS] Q  unknown /api path -> 404                       http=404 code=40400 no 401 leak for anonymous
[PASS] R  health stays anonymous                         http=200 code=0
```

对应需求：A/B/L → SRS §4.1.2 CSRF；C/E/F/G → §4.1.1 账号规则；H/I/P → §4.1.2 失败限制；
J/N → FR-AUTH-004；K/O → FR-AUTH-005、BR-RBAC-005；Q → api-spec §3.3 末注。

### 6.2 会话固定防护与令牌轮换

```
session id BEFORE login = 06E7CFFBA03ADF1569E11FF801CBE2B2
session id AFTER  login = BF6464CB509B87D971F26FF73FD77815
session id replaced: True
Set-Cookie: JSESSIONID=BF64...; Max-Age=43200; Expires=...; Path=/; HttpOnly; SameSite=Lax
logout with PRE-login CSRF token -> http=403 {"code":40300,...}
```

判定依据：SRS §4.1.2「登录成功后服务端必须更换会话标识」；Cookie 属性 `httpOnly` /
`SameSite=Lax` / `Path=/` / `Max-Age=43200`（= 12 小时绝对有效期）；api-spec §2.2「令牌轮换」。

### 6.3 登录锁定（真实账号）

```
# 同一登录名连续 5 次错误口令后，用【正确】口令再试
correct password while locked -> http=401 {"code":40101,"message":"登录名或密码错误"}
```

判定依据：SRS §4.1.2「锁定期间即使密码正确也拒绝；失败与锁定期间的响应内容保持一致」。

### 6.4 权限切面（404 收口）

B 的 5 个接口本身都在白名单里，为了让切面可被真实证明，临时给 `/api/health`
加了 `@RequiresPermission("oplog:read")` 并把它移出白名单，重新构建后：

```
anonymous      -> GET /api/health : http=401 {"code":40100,...}          # 认证闸在前
editor         -> GET /api/health : http=404 {"code":40400,"message":"资源不存在","data":null}
admin          -> GET /api/health : http=200
```

判定依据：SRS §4.4、BR-RBAC-004、INV-09——权限不足返回的 404 与「资源不存在」逐字节一致；
编辑（14 个权限点，不含 `oplog:read`）被拒，管理员（20 个，含 `oplog:read`）放行。
**验证后已还原这两处临时改动，最终构建里不存在上述注解。**

### 6.5 启动覆盖检查（漏声明即拒绝启动）

把 `/api/health` 移出白名单、且**不写** `@RequiresPermission`，重新构建部署后：

```
java.lang.IllegalStateException: 权限覆盖检查失败，应用拒绝启动（SRS BR-RBAC-003）：
- 缺少 @RequiresPermission 且未登记在白名单：/api/health → HealthController#health
```

判定依据：BR-RBAC-003。这条保证的是“新增接口忘了声明权限点”不会变成“对全体已登录用户开放”，
而是**部署就失败**。正常启动时日志里会有一条：
`权限覆盖检查通过：声明权限点的映射 N 个，白名单例外 6 个`。

### 6.6 数据库权限收口（2026-11-29 改版，原记录作废）

原来这一节记录的是「以 `cms_app` 直连，`DELETE` / `UPDATE` / `DROP` 全部被 `ERROR 1142` 拒绝」。
那套双账号模型已经移除（见 §2.5），命令不再可复现，所以这里改成记录**现在靠什么保证同一批约束**：

| 约束 | 现在由谁保证 |
|---|---|
| 留痕只增不改不删（INV-04） | `audit/` 不提供 update / delete 方法；`sys_operation_log` 同理（H） |
| 账号不可删除（BR-USER-002） | `UserMapper` 只提供查询与 `INSERT` / `UPDATE`，没有删除方法 |
| RBAC 运行期只读（BR-RBAC-002） | `RoleMapper` / `PermissionMapper` 只有查询方法 |
| 逻辑删除表没有物理删除（BR-DEL-002） | `article` / `category` / `tag` 走 `@TableLogic`，Service 不调 `deleteById` |

仍然可验证、且与本次改动无关的部分：`role` / `permission` / `role_permission` 三表是 2 / 27 / 34 行，
与 SRS §4.7 一致；`GET /api/auth/me` 返回编辑 14 个、管理员 20 个权限点（见 §6.1 的 K / O）。

### 6.7 空库重放

```
installed_rank  version  description      success
1               1        rbac             1
2               2        user             1
3               3        login throttle   1
```

`DROP DATABASE cms` 后重启 Tomcat，Flyway 从 V1 一路重放成功，无手工修补（DoD 第 2 条）。

### 6.8 本轮评审整改的验证（2026-11-29）

评审提了 7 条，逐条给出改动与验证方式：

| 评审意见 | 改动 | 验证结果 |
|---|---|---|
| 部署到 ROOT，不要 `/cms` 前缀 | `pom.xml` 改成 `<finalName>ROOT</finalName>` | 产物 `target\ROOT.war`；`http://127.0.0.1:8080/api/health` → 200；18 条用例在**无前缀**下 18/18 通过 |
| 日志会打印 BCrypt 哈希 | `logback.xml` 默认 INFO，并显式把各 mapper 包压到 WARN；删掉 `application.properties` 里无效的 `logging.level.*` | 跑完 18 条用例后抓 Tomcat 控制台：`Preparing:` **0** 行、`Parameters:` **0** 行、`$2a$10$` **0** 行、` DEBUG ` **0** 行；业务 INFO 仍在（`登录成功 userId=…`、`权限覆盖检查通过…`） |
| 认证查询带了 `password_hash` | 新增 `UserMapper#selectAuthRow`，只取 `id / role_id / status`；`/me` 改走 `selectProfileById`（不含哈希）；`CurrentUser` 去掉登录名 | 见代码注释；认证链路上不再出现该列 |
| `/api/health` 数据库挂了仍 200 UP，且回显异常类名 | 数据库不可用 → **503** + `status: DOWN` / `database: DOWN`，删除 `database_error` 字段，异常只进服务端日志 | 直接调用失败分支：`STATUS=503 SERVICE_UNAVAILABLE`，`data={status=DOWN, database=DOWN, checked_at=…}`，**无异常类名字段** |
| 白名单按通配放行、不分方法 | 改成「HTTP 方法 + 精确路径」`AuthzWhitelist.Route`；启动检查按方法逐个判定 | 新增接口不登记 → 启动失败并指出接口（机制同 §6.5）；`/api/media/**`、`/api/public/**` 通配已移除 |
| 媒体出口无法做到“可选认证” | `AuthInterceptor` 增加可选认证模式：有会话就识别身份，没有也放行，任何情况都不返回 401 | 见 `AuthzWhitelist.OPTIONAL_AUTH`（`GET /api/media/{mediaId}`、`GET /api/media/{mediaId}/download`）；媒体接口由 E 落地后生效 |
| 不要双账号权限管理 | 单数据源，删除 `migrationDataSource` 与 `R__app_grants.sql`；约束改由 Service 层保证 | 空库重放只剩 3 条迁移（§6.7）；Flyway 与应用共用一个连接池 |
| 登录耗时泄露账号是否存在 | 失败分支（不存在 / 已停用 / 锁定）也跑一次固定哑哈希的 `matches` | 预热后交替采样 8 轮：已存在 **192 ms** / 不存在 **199 ms**，差 **7 ms（4%）**，在噪声范围内 |

登录耗时原始数据：

```
已存在账号（密码错）: 228, 234, 187, 184, 187, 167, 194, 154   平均 192 ms
不存在的账号        : 309, 220, 229, 151, 183, 163, 157, 181   平均 199 ms
```

> 说明：第一次用 3 次采样测出来是 433 ms vs 352 ms，差值 81 ms——那是第一个批次吃到了 JVM/连接池冷启动，
> 不是代码差异。预热后交替采样，差值落到噪声级别。这也是为什么这一节的数字是可复现的：脚本里带了预热。

---

## 7 分支与提交

- 分支：`feat/be-m0-auth-rbac`（`team-division.md` §3.2 的 `feat/be-<模块>-<主题>`）
- 提交：Conventional Commits + 中文、动词开头、≤ 50 字（`git-standards.md`）
- 后端 PR 用 **merge commit** 合并，不 squash；审核人 **A + H**（闸门部分另加 **C**）

---

## 8 给别人留的口子

| 给谁 | 约定 |
|---|---|
| **C / G / D** | 需要“当前用户”时用 `CurrentUserHolder.get()`，**不要**再查一次 `user` 表 |
| **F** | 在 `WebMvcConfig.addInterceptors` 里按注释注册 `ArticleScopeBinder`，`order` 必须是 2；在 `MybatisPlusConfig.mybatisPlusInterceptor()` 里挂 `ArticleOwnershipInterceptor` |
| **F** | 判“是否管理员/是否持有某权限点”用 `PermissionService.hasPermission(currentUser, PermissionCode.X)`；**不要**自己写 `role == ADMIN` |
| **G** | 改 `user.status` / `user.role_id` 走 B 的 `UserService`（本期先只有 `UserAccountQuery` 只读 + `AuthService` 写；G 开工前 B 会补 `UserService.updateStatus/updateRole`）。改完不需要处理会话：`AuthInterceptor` 每请求查状态与角色 |
| **H** | `@OperationLog` 定义好后，在 `AuthController#login` / `#logout` 上补注解；登录失败那条不记登录名（BR-OPLOG-003） |
| **E** | 媒体出口已按「方法 + 精确路径」登记进 `AuthzWhitelist.OPTIONAL_AUTH`（`GET /api/media/{mediaId}`、`GET /api/media/{mediaId}/download`）。这是**可选认证**：有会话就识别身份、没有也放行，**任何情况都不返回 401**，所以作者能预览自己草稿里的媒体。判权请在 `MediaAccessPolicy` 里做，拒绝一律 404。新增第二条媒体路径时必须自己来登记，否则启动检查会失败 |

---

## 9 已知限制 / 待办

1. `GET /api/health` 是 M0 冒烟接口，进入 M1 前删除，或由 A 在 api-spec 登记。
2. `common/`、`JacksonConfig` 是 H 的占位实现，H 合入后请复核这两处是否与自己的版本冲突。
3. 本期**不写自动化测试**（`team-division.md` §3.7），但代码已保持可测：时间源是注入的 `Clock`，
   `PasswordEncoder` 是 Bean，`StorageService` 由 E 提供接口。
4. 权限覆盖检查覆盖 `/api/**`，白名单按**「HTTP 方法 + 精确路径」**登记（`AuthzWhitelist`
   的 `ANONYMOUS` / `LOGIN_ONLY` / `OPTIONAL_AUTH`）。刻意不用 `/**` 通配：否则以后在
   `/api/media/**` 或 `/api/public/**` 下新增接口会自动同时绕过登录拦截和覆盖检查。
   新增例外必须由作者自己来登记，否则启动失败并指出是哪个接口。
5. `GET /api/health` 在数据库不可用时返回 **503** + `status: DOWN`（不再返回 200 UP），
   且不回显异常类名；异常细节只进服务端日志。数据库不可用时该接口要等连接池超时（默认 10 s）才响应，
   只适合低频探针。

### 9.1 尚未完全验证的点（诚实清单）

以下三条**没有拿到端到端证据**，评审时请按这里写的口径理解，不要当成已验证：

1. **健康检查的 503 只在“直接调用”层面验证过，没有在“运行中的 Tomcat 上把数据库拔掉”验证过。**
   - 已做：用真实依赖类路径直接调用 `HealthController#health()`，DataSource 指向不存在的端口，
     结果 `STATUS=503 SERVICE_UNAVAILABLE`、`data={status=DOWN, database=DOWN}`、无异常类名字段。
   - 没做：停掉 MySQL 服务后访问 `/api/health`。原因是停止 Windows 服务需要管理员权限，
     当前会话不是管理员（`Stop-Service MySQL80` 被拒），且不能用“改连接串重启”替代
     ——数据库不可用时 Flyway 会让应用直接启动失败，那时根本没有 `/api/health` 可访问。
   - 想补：以管理员身份执行 `net stop MySQL80`，保持应用运行，访问 `/api/health` 应得 503，
     再 `net start MySQL80` 恢复。

2. **媒体出口的“可选认证”没有端到端验证。**
   - 已做：`AuthzWhitelist.OPTIONAL_AUTH` 登记了两条精确路由，`AuthInterceptor` 的可选认证分支
     有代码路径与单元级判读（有会话 → 设置 `CurrentUser`；无会话 → 放行，不抛 401）。
   - 没做：真实请求 `GET /api/media/{mediaId}`。这两个接口属于 E，尚未实现；
     在它们落地前没有任何 `HandlerMethod` 会命中可选认证分支，覆盖检查也只能验证“登记存在”。
   - 想补：E 合并 #29 后，用「匿名请求已发布媒体 → 200」「作者请求自己草稿的媒体 → 200」
     「其他编辑请求同一地址 → 404」三条用例验证；拒绝仍必须由 `MediaAccessPolicy` 返回 404。

3. **登录耗时是 HTTP 端到端测量，绝对值不具普适性。**
   - 已做：预热后交替采样 8 轮，已存在 192 ms vs 不存在 199 ms（差 7 ms）。
   - 没做：多次测量取分位数、在目标机器上复现。`Invoke-WebRequest` 本身有几百毫秒开销，
     所以两个绝对值都被放大；**有意义的只有“两者之差”**，不是 192/199 这两个数。
   - 想补：若要更硬的证据，用 JMH 或直接在 Service 层对 `AuthService#login` 计时，
     去掉 HTTP 开销后再比较。

另外两条**由设计决定、不是遗漏**：

4. 数据库层的三条约束（留痕只增、RBAC 运行时只读、逻辑删除表无 DELETE）已从“数据库权限拒绝”
   降级为“Service 层不提供方法”。本期不写自动化测试，所以这条只有代码审查能保证；
   如果以后有人给 `audit/` 加了一个删除方法，不会有任何测试报警。这是 §2.5 那次简化的已知代价。
5. 权限切面对 B 自己的 5 个接口不生效（它们都在白名单里），所以 §6.4 是用“临时给
   `/api/health` 加注解”的方式验证的，验证后已还原。等 C/D/G 的接口合入后，
   这条应该由它们的真实接口来长期覆盖。
