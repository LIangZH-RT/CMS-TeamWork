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
| 迁移 | `V1__rbac.sql`、`V2__user.sql`、`V3__login_throttle.sql`、`R__app_grants.sql` | `src/main/resources/db/migration` |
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
│ V11__article_media_fk (C)     │            │  已经执行过的版本不会被重跑    │
│ R__app_grants.sql   (B)       │            │  新增的版本按顺序补跑          │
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

### 2.5 一个库、两个账号

| 账号 | 权限 | 谁在用 |
|---|---|---|
| `cms_migrate` | 该库 DDL + `GRANT OPTION` | **只有** Flyway（`FlywayConfig`） |
| `cms_app` | 只有 `R__app_grants.sql` 授予的表级 DML | 应用的业务代码（`dataSource`，`@Primary`） |

这不是洁癖。`R__app_grants.sql` 里：

- `audit_log`、`sys_operation_log` → 只 `SELECT` / `INSERT`
- `user`、`category`、`tag`、`article` → 不授 `DELETE`（逻辑删除）
- `role`、`permission`、`role_permission` 与三张字典表 → 只 `SELECT`

于是"留痕只增不改不删"（INV-04）、"账号不可删除"（BR-USER-002）、"角色权限运行期不可改"
（BR-RBAC-002）从"我们没写那个接口"变成了**数据库拒绝**。写错代码也做不到。

### 2.6 口令为什么必须走环境变量

`application.properties` 里只有占位符：

```properties
cms.db.app.password=${CMS_DB_APP_PASSWORD:}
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
| `CMS_DB_APP_USER` / `CMS_DB_APP_PASSWORD` | 应用账号 | `cms_app` / 随机 |
| `CMS_DB_MIGRATE_USER` / `CMS_DB_MIGRATE_PASSWORD` | 迁移账号 | `cms_migrate` / 随机 |
| `CMS_DB_GRANT_HOST` | 账号 host 部分 | `%`（本地开发） |
| `CMS_STORAGE_ROOT` | 媒体落盘根（E 用） | `./storage` |

### 3.2 用脚本一次做完

```powershell
# 在仓库根目录；会读 CMS_MYSQL_ROOT_PASSWORD，没设就交互式输入
$env:CMS_MYSQL_ROOT_PASSWORD = '<你的 MySQL root 口令>'
powershell -ExecutionPolicy Bypass -File scripts/mysql/bootstrap-db.ps1
```

脚本做三件事：建库 → 建两个账号并给迁移账号授权 → 把 §3.1 的变量写进**用户级**系统环境变量。
它不把口令写进任何文件。

> 注意：脚本跑完后**必须重开 IDE / 命令行窗口**，已经打开的进程读不到新的环境变量。

### 3.3 手工做（不想用脚本时）

```sql
CREATE DATABASE IF NOT EXISTS cms DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'cms_migrate'@'%' IDENTIFIED BY '<迁移口令>';
CREATE USER IF NOT EXISTS 'cms_app'@'%'     IDENTIFIED BY '<应用口令>';
GRANT ALL PRIVILEGES ON cms.* TO 'cms_migrate'@'%' WITH GRANT OPTION;
GRANT USAGE ON *.* TO 'cms_app'@'%';
FLUSH PRIVILEGES;
```

然后自己设 §3.1 的环境变量。应用账号的表级权限**不要手工给**，由 `R__app_grants.sql` 在首次启动时授予。

---

## 4 打包与部署

```powershell
$env:JAVA_HOME = 'D:\soft\java\jdk21'      # JDK 21
cd D:\1\CMS-B\CMS-TeamWork
mvn -B '-Dmaven.test.skip=true' clean package
# 产物：target\cms.war
```

部署到 Tomcat 10.1：

```powershell
$tc = 'D:\1\apache-tomcat-10.1.52-windows-x64\apache-tomcat-10.1.52'
Copy-Item target\cms.war "$tc\webapps\cms.war" -Force
& "$tc\bin\catalina.bat" run
```

上下文路径是 **`/cms`**（`pom.xml` 的 `<finalName>cms</finalName>`）。api-spec 里的路径都是
**相对于上下文根**的，实际访问要带前缀：`http://127.0.0.1:8080/cms/api/...`。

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

### 6.6 数据库层的权限收口（INV-04）

以**应用账号** `cms_app` 直连数据库：

```
SELECT COUNT(*) FROM cms.role;             -> 2        （允许）
SELECT COUNT(*) FROM cms.permission;       -> 27       （允许）
SELECT COUNT(*) FROM cms.role_permission;  -> 34       （允许）
DELETE FROM cms.user WHERE id = -1;        -> ERROR 1142 DELETE command denied
UPDATE cms.role SET name='x' WHERE id=-1;  -> ERROR 1142 UPDATE command denied
DROP TABLE cms.login_throttle;             -> ERROR 1142 DROP command denied
```

判定依据：INV-04、BR-USER-002、BR-RBAC-002。这三条拒绝**不是代码约定，是数据库拒绝**——
即使有人写了删除留痕的代码，也执行不了。RBAC 三张表的行数（2 / 27 / 34）同时验证了
V1 种子与 SRS §4.7 的清单一致。

### 6.7 空库重放

```
installed_rank  version  description      success
1               1        rbac             1
2               2        user             1
3               3        login throttle   1
4               NULL     app grants       1
```

`DROP DATABASE cms` 后重启 Tomcat，Flyway 从 V1 一路重放成功，无手工修补（DoD 第 2 条）。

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
| **E** | `/api/media/**` 已登记为匿名白名单（可选认证）。请在 `MediaAccessPolicy` 里判权，拒绝一律 404、不返回 401 |

---

## 9 已知限制 / 待办

1. `GET /api/health` 是 M0 冒烟接口，进入 M1 前删除，或由 A 在 api-spec 登记。
2. `common/`、`JacksonConfig` 是 H 的占位实现，H 合入后请复核这两处是否与自己的版本冲突。
3. 本期**不写自动化测试**（`team-division.md` §3.7），但代码已保持可测：时间源是注入的 `Clock`，
   `PasswordEncoder` 是 Bean，`StorageService` 由 E 提供接口。
4. 权限覆盖检查目前只覆盖 `/api/**`；`/api/health`、`/api/auth/*`、`/api/public/**`、`/api/media/**`
   在 `AuthzWhitelist` 中登记。
