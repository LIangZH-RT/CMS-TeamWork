# CMS-TeamWork · 技术博客内容管理系统

> 一个由 8 人团队从需求规格、接口契约、数据库设计一路做到前后端实现的内容管理系统。
> 系统采用**前后端分离的单体架构**：Spring 后端是唯一的内容写入者，博客前台与管理员后台共用一套 Vue 3 单页应用。

**我们真正想证明的一件事：权限模型不应该是「界面上把按钮藏起来」，而应当是可以被逐条验证的结构性事实。**

---

## 目录

- [项目简介](#项目简介)
- [系统架构](#系统架构)
- [核心设计](#核心设计)
- [文章状态机](#文章状态机)
- [功能一览](#功能一览)
- [技术选型](#技术选型)
- [数据模型](#数据模型)
- [文档驱动与可执行契约](#文档驱动与可执行契约)
- [仓库结构](#仓库结构)
- [部署与运行](#部署与运行)
- [团队协作](#团队协作)

---

## 项目简介

CMS 面向两类使用者：

- **内容编辑**在后台撰写文章、上传封面图与音频、选择分类标签、提交审核；
- **管理员**审核稿件、驳回或通过、下架已发布内容、维护分类与用户、查看操作日志。

博客前台面向匿名访客，只展示已经审核通过并发布的文章，支持分类导航、标签筛选与关键字搜索。

系统围绕**两个角色、六个文章状态、七类流转留痕**建模。角色互斥——一个账号只有一个角色——因此「作者不能审核自己的文章」是模型自带的结论，而不是一条需要运行时检查、且漏写一处就失效的规则。

---

## 系统架构

```mermaid
flowchart TB
    Browser["浏览器 · Vue 3 SPA<br/>博客前台 + 管理员后台"]
    Nginx["Nginx<br/>静态资源 · 反向代理 /api/**"]
    Browser -- "同源 · Session Cookie + X-XSRF-TOKEN" --> Nginx

    subgraph App["Spring 6 + Spring MVC 单体（WAR · Tomcat 10.1）"]
        DS["DispatcherServlet"]
        Auth["认证拦截器<br/>未登录 401 · CSRF 403"]
        Bind["归属 scope 绑定"]
        Log["操作日志切面"]
        Perm["权限切面<br/>权限不足 404"]
        Ctl["Controller"]
        Svc["Service<br/>归属闸 · 状态机"]
        MP["MyBatis-Plus 插件链<br/>行级归属拦截 · 分页 · 乐观锁"]
        Task["@Scheduled<br/>到期发布 · 媒体清理"]
        DS --> Auth --> Bind --> Log --> Perm --> Ctl --> Svc --> MP
        Task --> Svc
    end

    Nginx --> DS
    MP --> DB[("MySQL 8<br/>16 张表 · Flyway 迁移")]
    Svc --> Disk[("本地磁盘 · 媒体存储")]
```

三层职责被刻意分开：**拦截器**只做认证、会话与 CSRF；**AOP 切面**只做权限与操作日志；**Service 与状态机**负责归属与状态。没有任何一层同时承担两件事。

---

## 核心设计

### 三道闸门：权限、归属、状态

每一次后台请求都要依次穿过三道彼此独立的闸门。

| 闸门 | 强制位置 | 拒绝结果 |
|---|---|---|
| **权限闸** | `@RequiresPermission` + AOP 切面 | 404 |
| **归属闸** | MyBatis-Plus 行级拦截器，自动追加作者条件 | 404 |
| **状态闸** | 文章状态机，带前置条件的 UPDATE | 409 |

三条设计决定让它们真正「关得住」：

- **权限判定只有一处**。每个 Controller 方法必须声明权限点或登记在白名单；**漏声明时应用直接拒绝启动**，而不是默认放行。启动时还会断言声明了权限点的 Controller 确实是 AOP 代理——防止切面配置被漏掉后「看起来有校验、其实没有」。
- **归属隔离下沉到数据层**。编辑只能看到自己的文章，全状态一视同仁。这条条件不是由每个 Service 手写，而是由拦截器自动追加；手写意味着七条读路径各漏一次都不会报错，而拦截器只认一个 scope 设置点。
- **状态迁移只有一个写入口**。文章状态没有 `setStatus`，也不存在任何带文章状态的请求 DTO。进入「已发布」的唯一路径是管理员审核通过——编辑不能自行发布，管理员不能手动发布，下架文章也不能直接恢复。

### 拒绝不泄露存在性

权限不足、资源不属于当前用户、媒体不可访问——**一律返回 404**，响应体与「资源不存在」逐字节一致。401 只保留给「根本没有登录」，因为它不携带任何目标资源的信息。

这样，攻击者无法仅凭状态码分辨「这篇文章不存在」与「它存在但不是你的」，也就无法用系统本身去探测他人的内容。

### 媒体单一出口

图片与音频的每一次访问都要经过同一个判权入口，由应用读盘返回。磁盘目录不挂在任何静态资源路径上，也不由 Nginx 直接托管。

这不是为了绕远路：Nginx 直发加上「UUID 路径猜不到」，安全性就只剩下「猜不到」；而下架之后文件仍在磁盘上，匿名访客依然可以访问。「猜不到」不等于「不可访问」，所以媒体判权与文章状态实时关联，且**不做任何缓存**。

### 留痕只增不改

文章的每一次流转——提交、审核通过、驳回、下架、撤回、改期、到期自动发布——都会写入只增不改的留痕表。审核结论、驳回意见、发生时间都可追溯。对应的 Service 包不提供任何更新或删除留痕的方法。

「仅无任何留痕的草稿可删除」这条规则也因此有了结构约束：删除草稿时以「该文章不存在任何流转记录」为前提，从未提交过的草稿才能被删除。

### 正文只存 Markdown 原文

后端不渲染、不消毒、不接受 HTML、脚本或 iframe。理由很直接：**一旦开始消毒，就等于承认这里可以进 HTML**。安全问题应该在入口处收窄，而不是在出口处补救。视频只接受 `https` 链接，不下载、不转码。

---

## 文章状态机

```mermaid
stateDiagram-v2
    [*] --> DRAFT: 创建
    DRAFT --> PENDING_REVIEW: 提交审核
    PENDING_REVIEW --> REJECTED: 驳回
    PENDING_REVIEW --> SCHEDULED: 审核通过 · 定时发布
    PENDING_REVIEW --> PUBLISHED: 审核通过 · 立即发布
    REJECTED --> PENDING_REVIEW: 修改后重新提交
    SCHEDULED --> PUBLISHED: 到期自动发布
    SCHEDULED --> DRAFT: 撤回
    PUBLISHED --> UNPUBLISHED: 下架
    UNPUBLISHED --> PENDING_REVIEW: 修改后重新提交
```

- **驳回是独立状态**，不是草稿的同义词：编辑能一眼分辨「还没写完」与「被打回」。
- **待发布是可纠错窗口**：可以改期（内容未变，原审核结论继续有效），也可以撤回（回到草稿，结论作废，需要重审）。
- **已下架不是终态**：但必须重新过审才能再次公开，不存在「恢复上架」的捷径。
- 每次迁移都是带完整前置条件的条件更新；编辑保存用版本号做乐观锁，版本冲突返回 409，绝不静默覆盖他人保存。
- 批量审核通过、批量下架、批量删除草稿**逐条独立事务**，单条失败不影响其余。

---

## 功能一览

| 模块 | 能力 |
|---|---|
| **博客前台** | 首页与分类导航（分类树、标签侧栏）、分类页、标签多选筛选、标题摘要关键字搜索、文章详情（安全 Markdown 渲染、媒体在线播放、https 视频内嵌）、统一 404 |
| **认证与账号** | 编辑注册、登录 / 登出、登录成功更换会话标识、连续失败锁定、会话绑定 CSRF 令牌、登录 / 登出后轮换 |
| **权限与角色** | 27 个权限点、两个角色、启动时权限覆盖检查、菜单与按钮由权限点驱动 |
| **文章管理** | 创建、编辑、草稿、按状态筛选、多字段排序与时间范围、乐观锁、逻辑删除 |
| **提交流程** | 提交审核、撤回、改期、到期自动发布 |
| **审核** | 审核队列与详情、审核标准版本、通过 / 驳回、下架、批量通过 / 批量下架 |
| **分类与标签** | 两级分类树、同级排序、启停、逻辑删除；标签随文创建、多标签交集筛选 |
| **媒体** | 图片（jpg / jpeg / png / gif / webp，单文件 5 MB）、音频（mp3 / m4a / wav / ogg，单文件 20 MB）上传、在线预览、下载；按真实文件格式校验，不只看扩展名 |
| **留痕与日志** | 七类流转留痕、列表展示最近一次驳回 / 下架原因、系统操作日志查询 |
| **用户管理** | 用户列表、启用停用、分配角色；至少保留一个启用状态的管理员 |
| **公开接口** | 已发布文章列表与详情、分类导航聚合、关键字搜索、文章状态计数 |

每个接口都有明确的需求追溯编号；接口契约以 OpenAPI 形式维护，并与后端源码路由自动对账。

---

## 技术选型

| 层 | 选型 | 说明 |
|---|---|---|
| 前端 | Vue 3 · Vite · Element Plus · Pinia · Vue Router · Axios · md-editor-v3 | 单页应用，同源请求 `/api/**` |
| 后端 | Java 21 · **Spring Framework 6.2 + Spring MVC** | 不用 Spring Boot，Java 配置类手工装配，单一 `DispatcherServlet` 容器 |
| 认证与 CSRF | Spring MVC `HandlerInterceptor` + 服务端会话 | 不用 Spring Security 框架，密码哈希只引 BCrypt 工具包 |
| 授权 | Spring AOP 权限切面 + MyBatis-Plus 行级拦截器 + 状态机 | 三道闸门各司其职 |
| 持久化 | MyBatis-Plus · MySQL 8 · HikariCP | 逻辑删除；手写 XML 承载窗口函数与归属条件 |
| 迁移 | Flyway | 启动时自动迁移，迁移脚本是表结构的唯一真源 |
| 后台任务 | Spring `@Scheduled` | 到期发布、未关联媒体清理；幂等靠 SQL 条件，不靠调度器 |
| 部署 | Maven WAR · Tomcat 10.1 · Nginx | 同源反向代理，接口不带应用前缀 |

**刻意不引入**的东西，每一条都有理由：

| 不引入 | 原因 |
|---|---|
| Spring Boot | 课程目标是理解每个 Bean 如何装配；使用框架自动配置会把这个过程藏起来 |
| Spring Security 框架 | 认证与 CSRF 只占两条拦截器，引入整套框架反而模糊了「权限只在切面判」的边界 |
| 任何缓存（Redis、本地缓存） | 缓存会把「下架后媒体立即不可访问」悄悄变成「最多 N 秒后」，而这正是整套设计里唯一落在静态资源上的越权面 |
| 消息队列、Quartz、JWT、独立检索服务 | 单体 + 单实例已足够；每多一个组件，就多一处状态来源和一处不一致的可能 |

---

## 数据模型

16 张表按 BCNF 设计，多处有意的受控冗余都写明了理由。按职责分组：

| 分组 | 表 | 要点 |
|---|---|---|
| 账号与权限 | `user`、`role`、`permission`、`role_permission`、`login_throttle` | 一人一角色；登录失败按登录名计数，不存在的账号也计数且响应一致 |
| 内容 | `article`、`article_tag`、`category`、`tag` | 两级分类、扁平标签；逻辑删除；版本号乐观锁 |
| 媒体 | `media_file`、`media_format`、`media_purge_job` | 格式字典消除 MIME 的传递依赖；清理失败单独记录并重试 |
| 审核与留痕 | `audit_log`、`sys_operation_log`、`reject_category`、`review_standard` | 留痕只增；驳回类别与审核标准版本建字典表 |

约束分层清楚：数据库只放结构性、简单的约束（外键、唯一键、少量 CHECK），跨行与条件复杂的规则放在 Service 层，并逐条标注规则编号。

---

## 文档驱动与可执行契约

这个项目在写第一行代码之前，先写完了需求、接口与表结构。四份文档按优先级构成单一事实来源：

| 文档 | 内容 |
|---|---|
| 需求规格说明书 | 业务规则、状态机、权限矩阵、必须失败的组合、验收标准 |
| 接口规范 + OpenAPI | 44 个接口的路径、字段、错误码、分页与权限点对照 |
| 数据库表规格 | 16 张表的字段、约束、范式论证与迁移顺序 |
| 架构设计 | 包结构、10 条不变量及其强制位置、决策由来 |

但仅有文档不足以防止漂移——两张文档同时写错同一件事时，它们看上去反而更自洽。所以契约是**可执行的**：构建会把源码里声明的每个接口与 OpenAPI 契约对账，并检查权限白名单不存在指向已删路由的死条目。接口改了却不同步契约，构建失败，而不是等到联调时才发现。

前端另有一套契约 mock，可以脱离后端完整运行全部页面，用于演示和前端开发。

---

## 仓库结构

```
src/main/java/com/cmsteamwork/cms/
├─ config/      手工装配：数据源、MyBatis-Plus、Flyway、WebMvc、AOP、调度
├─ auth/        注册、登录、会话与 CSRF 拦截器
├─ security/    权限切面、权限白名单与启动检查、归属 scope
├─ article/     文章读写、状态机、提交 / 撤回 / 改期
├─ taxonomy/    两级分类与标签
├─ media/       上传、在线访问与下载出口、媒体判权
├─ audit/       流转留痕的写入与查询
├─ publicapi/   匿名公开读
├─ system/      用户管理、角色权限点、操作日志
├─ task/        到期发布与媒体清理
└─ common/      统一响应体、错误码、共享 DTO、操作日志注解

src/main/resources/db/migration/   Flyway 迁移 V1～V11
web/    Vue 3 单页应用（博客前台 + 管理员后台）与契约 mock
doc/    接口、架构、表结构、分工与设计文档
```

后端按**功能域**分包，而不是按 controller / service / mapper 分层——一次改动只应横跨一个目录，而不是四个。依赖方向是硬约束：`common` 不依赖任何业务包，`security` 不反向依赖业务包，`publicapi` 不被后台包依赖。

---

## 部署与运行

### 0 先决条件

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | **21** | `pom.xml` 的 `maven.compiler.release=21` |
| Maven | 3.9+ | 打包 WAR |
| MySQL | **8.0+** | 库名默认 `cms`，`utf8mb4_0900_ai_ci` |
| Tomcat | **10.1**（Jakarta EE 10） | **不能用 Tomcat 9**：Spring 6 依赖 `jakarta.servlet`，Tomcat 9 只有 `javax.servlet`，启动即报类找不到 |
| Node.js | 20.19+ / 22.12+ | 仅前端构建需要 |
| Nginx | 任意稳定版 | 生产部署用，负责静态资源 + 反向代理 `/api/**` |

**上下文路径约定（ROOT）**：`pom.xml` 的 `<finalName>ROOT</finalName>` 让产物是 `ROOT.war`，部署后上下文路径为 `/`，接口就是同源的 `/api/**`，不带任何应用前缀。若你强行部署到 `/cms`，所有接口、前端代理与 OpenAPI 契约都要多一层前缀——本项目不做这种部署。

### 1 配置数据库与环境变量

口令**只走系统环境变量**，`application.properties` 里只有占位符，仓库中没有任何凭据。

```bash
# 1) 建库（Flyway 只建表，不建库）
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS cms DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
```

以 Windows 用户环境变量为例（设置后**必须重开终端 / 重启 IDE**，已运行的进程读不到新值）：

| 变量 | 示例 | 说明 |
|---|---|---|
| `CMS_DB_URL` | `jdbc:mysql://127.0.0.1:3306/cms?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=UTC` | JDBC 连接串 |
| `CMS_DB_SCHEMA` | `cms` | 库名 |
| `CMS_DB_USER` / `CMS_DB_PASSWORD` | `root` / 本机口令 | 本地开发用同一账号即可；口令为空时应用**直接拒绝启动** |
| `CMS_STORAGE_ROOT` | `D:\cms-storage` | 媒体落盘根目录，不能放进任何静态资源路径 |
| `CMS_PUBLISH_SCAN_INTERVAL` | `15000` | 到期发布扫描间隔（毫秒），默认 15 s |

也可以用脚本一次性做完（建库 + 写入用户级环境变量）：

```bash
CMS_MYSQL_ROOT_PASSWORD='<root 口令>' powershell -ExecutionPolicy Bypass -File scripts/mysql/bootstrap-db.ps1
```

本地库"脏了"不必手工修表：`DROP DATABASE cms;` 后重启 Tomcat，Flyway 会从 `V1` 一路重放到 `V11`。**已合并的迁移脚本永不修改**，结构变更只能追加 `V<下一个空号>__*.sql`。

### 2 方式一：命令行（Maven + 外部 Tomcat）

#### 2.1 打包

```bash
export JAVA_HOME=/path/to/jdk-21
mvn -B -Dmaven.test.skip=true clean package
# 产物：target/ROOT.war
```

#### 2.2 部署到 Tomcat 10.1

```bash
TC=/path/to/apache-tomcat-10.1.x

# 必须先清掉旧的 ROOT 目录，否则同名部署会残留旧类与旧资源
rm -rf "$TC/webapps/ROOT" "$TC/webapps/ROOT.war"
cp target/ROOT.war "$TC/webapps/ROOT.war"

# 前台启动（Ctrl+C 停止）；Linux 用 bin/startup.sh，Windows 用 bin/startup.bat
"$TC/bin/catalina.sh" run
```

启动成功的判断标准（缺一不可）：

```text
Flyway … Successfully applied 11 migrations … now at version v11
权限覆盖检查通过：声明权限点的映射 N 个，白名单例外 N 个
```

- Flyway 失败 → 库没建、账号口令错或连接串时区不对。
- **"权限覆盖检查通过"没有出现，而是启动失败** → 有 Controller 漏了 `@RequiresPermission` 或没登记白名单。这是**故意的**：宁可部署失败，也不要"看起来有权限校验、其实没有"。

#### 2.3 冒烟验证

```bash
curl -i http://127.0.0.1:8080/api/health
# 200 + status=UP / database=UP；数据库不可用时为 503 + DOWN

powershell -ExecutionPolicy Bypass -File scripts/verify/auth-smoke.ps1
# 18 条认证 / 会话 / CSRF / RBAC 用例，默认 BaseUrl=http://127.0.0.1:8080
```

种子管理员为 `admin` / `Admin@12345`（见 `V2__user.sql`），**真实部署前必须改掉**。

#### 2.4 前端构建与 Nginx 同源部署

前端只请求相对路径 `/api/**`（`baseURL` 为空），所以生产环境必须与后端**同源**：

```bash
cd web
npm ci
npm run build          # 产物在 web/dist/，不提交
```

Nginx 配置要点：

```nginx
server {
    listen 80;
    server_name cms.example.com;

    # 历史模式路由（createWebHistory）：任何前端路由都要回落到 index.html
    root /var/www/cms/dist;
    location / {
        try_files $uri $uri/ /index.html;
    }

    # 同源反向代理，不加任何前缀 —— 与 ROOT 上下文、契约和 Cookie 的 SameSite=Lax 一致
    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        client_max_body_size 25m;   # 与 web.xml 的 multipart 上限一致（单文件 20 MB）
    }

    # 媒体不走 Nginx：storage/ 不映射任何静态路径，必须经应用判权（/api/media/**）
}
```

会话 Cookie 的 `SameSite=Lax` 依赖同源，因此不要前后端分域部署。

### 3 方式二：IntelliJ IDEA（本地开发）

IDEA **Ultimate** 才有完整的 Tomcat 支持（Community 版需用 Smart Tomcat 插件或上面的命令行方式）。

1. `File → Project Structure → Project`：SDK 选 **21**，Language level 选 **21**。Java 文件全飘红、`jakarta.servlet` 找不到，先查这里。
2. 先配好第 1 节的环境变量，然后**重启 IDEA**。
3. `Run → Edit Configurations → + → Tomcat Server → Local`：

| 项 | 值 |
|---|---|
| Application server | Tomcat 10.1.x |
| Deployment | `CMS:war exploded` |
| Application context | `/` |
| HTTP port | `8080`（被占用时换 `8081`） |
| Before launch | `Make` + `Build Artifacts` |

4. 启动后访问 `http://localhost:8080/api/health`，返回 `200` 且 `database=UP` 即成功。

> IDEA 的 artifact 上下文名默认是 `CMS_war_exploded`，**不是**本项目的约定。务必把 Application context 改回 `/`；若用于跑验证脚本，也可以保留并给脚本传 `-BaseUrl http://localhost:8080/CMS_war_exploded`。

5. 前端在另一个终端跑开发服务器（Vite 负责把 `/api` 代理到 8080）：

```bash
cd web
npm install
npm run dev            # http://localhost:5173 ，接真实后端
npm run dev:mock       # 不启动后端，契约 mock 应答全部 /api
```

`web/.env.development` 默认 `VITE_USE_MOCK=false`、`VITE_API_TARGET=http://localhost:8080`。后端换了端口，就复制 `.env.example` 为 `.env.development.local`（不入库）覆盖 `VITE_API_TARGET`。

IDEA 的 Database 面板：Driver 选 **MySQL**（不要选 AWS Aurora，否则报 `software.amazon.jdbc.Driver` 找不到），Host `localhost`、Port `3306`、Database `cms`；连上后应看到 16 张业务表 + `flyway_schema_history`。

### 4 常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| `jakarta.servlet` / `javax.servlet` 找不到 | 用了 Tomcat 9 | 换 Tomcat 10.1 |
| `数据库口令未配置` | 未设 `CMS_DB_PASSWORD` | 设环境变量后重启 IDE / 终端 |
| `Unknown database 'cms'` | 没建库 | 先执行 `CREATE DATABASE` |
| 接口 404，路径多出 `/cms` 或 `/CMS_war_exploded` | 上下文不是 ROOT | 部署 `ROOT.war` 或把 IDEA 的 context 改成 `/` |
| 前端页面能开但接口 401/403 | 前后端不同源或 Cookie 被丢 | 用 Nginx / Vite 代理成同源；生产加 HTTPS + `Secure` |
| `sort=updated_at,desc` 报 40018 | 旧版本绑定缺陷 | 已修复；确认部署的是 `main` 上含修复的构建 |
| 媒体 404（刚下架的文章） | 判权与状态实时关联，且不做缓存 | 这是预期行为，不是 bug |

更多细节见 `doc/be/b-auth-runbook.md`（命令行打包 / 部署 / 验证）与 `doc/be/h-idea-runbook.md`（IDEA 与数据库面板）。

---

## 团队协作

8 人按模块与数据表所有权划分，每张表只有一个所有者，跨域读写必须经过所有者的 Service：

| 成员 | 职责 |
|---|---|
| A | 统筹、前端全部页面、公开读接口、接口契约与合并审核 |
| B | 工程骨架、认证、RBAC 与权限切面 |
| C | 文章读写与逻辑删除 |
| D | 审核流与批量操作 |
| E | 媒体与后台任务 |
| F | 分类标签与归属隔离 |
| G | 状态机、提交流程、用户管理 |
| H | 公共横切、留痕、操作日志切面 |

模块未就绪时，依赖方在自己包内声明端口、由对方实现适配——**禁止在别人的包里写替代实现**。这条约定让 8 条并行分支在合并时冲突降到最低，也让所有权始终清晰。
