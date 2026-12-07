# 进度与决策记录

> 本文件是**当前状态快照**，不是流水账：只回答"现在在哪、接下来做什么、为什么这么定"。
> 每次实质性改动后更新对应小节。逐条变更历史见 git 提交记录——本文件**不保留历史副本**，因为同一份事实存两份、两份互相吻合，已经在本项目里造成过两次漏项。
> 路径：`doc/context/progress-tracker.md`（2026-09-29 起从 `context/` 迁入）

---

## Current Phase

**M4 主干整合完成（2026-12-06）：#31 / #29 / #30 依次合入 `main`。** H 的 `common/` 与 `@OperationLog`、G 的流程状态机与用户/角色管理、A 的公开读 #30/#31/#32 都在主干上；`mvn -o test` 32 项通过，`web` vitest 108 项、eslint、`vite build` 通过。**未做真实后端联调**：本机 MySQL 服务停止、无 Tomcat 10.1，启动验证留待 M4 收尾。

`src/` 44 个接口已全部有实现；`web/` 开发默认已切到真实后端（`VITE_USE_MOCK=false`），契约 mock 保留为 `npm run dev:mock` 的演示路径。分工见 `doc/context/team-division.md`。

**M4 合并顺序与冲突**（依赖决定，与 2026-12-04 那次同理）：#31 先（`@OperationLog`、`common/aop`、`audit/` 正式版是所有写接口补注解的前提）→ #29 → #30。唯一文件级冲突在 `audit/AuditRecord.java` 与 `audit/AuditWriter.java`：G 分支上那两份是 H 合入前 D 的替身，HEAD 侧是 H 的正式版且为逻辑超集（多 `actorType`、`relatedApprovalId`、`autoPublish` 与 AUD-06/07）。按模块所有者取 HEAD，G 的 `submit` / `withdraw` / `reschedule` 三个工厂签名一致，`ArticleStateMachine` 三处调用未改；`AuditTrailAdapter` 构造参数按 13 参 signature 调整。

**2026-09-29 方向调整：`CMS-SRS.md` 转为主文档。** 此前的方向是绕的——SRS 抬头写"导出版本、请勿直接修改，内容的唯一事实来源为 `doc/context/project-overview.md`"，而 project-overview 又反过来写"发生表述冲突时以 SRS 为准"。两头互相指认，谁也定不了谁是源。

**当前需求基线：`CMS-SRS.md` v2.6（2026-11-23，在 v2.5 冻结基线上补齐课程评分项：RBAC、AOP 权限与操作日志、多级分类、批量、逻辑删除、媒体下载）。** SRS 已明确为唯一对外交付主文档；`project-overview.md` 仅为背景与取舍记录。内部架构和旧记录不得覆盖当前 SRS 的规则。

## Current Goal

按 `doc/context/team-division.md` 进入后端 M0：B 先合入 M0 最小骨架（WAR 在 Tomcat 10.1 启动、`DataSource` 连通、Flyway Bean 迁移、`GET /api/health`，architecture §2.10），之后其他人并行开工，登录与 CSRF 拦截器、两个切面和归属 scope（F）放到 M1；H 写 `common/`（含 Jackson、校验器与 404 映射）、各表所有者按 `doc/db/schema.md` 写 V1～V11。本阶段不安排测试。v2.6 新增章节由 A 用自己的话改写定稿（`doc/ai-log/README.md`）。

## Completed

**2026-12-07 README 补「部署与运行」章节** —— 只改文档，不动代码。
- 覆盖：先决条件（JDK 21 / Tomcat 10.1 / MySQL 8 / Node 20.19+）、环境变量与建库、命令行 `mvn package` → `ROOT.war` → 外部 Tomcat、启动成功判据（Flyway 到 v11 + 「权限覆盖检查通过」）、`/api/health` 与 `scripts/verify/auth-smoke.ps1` 冒烟、前端 `npm run build` + Nginx 同源反代（`try_files` 回落、`client_max_body_size 25m`、`storage/` 不经 Nginx）、IDEA Ultimate 的 Tomcat 运行配置（context 必须 `/`）与 Vite 代理、常见问题表。
- 内容全部对照现有事实核对：`pom.xml` 的 `finalName=ROOT`、`application.properties` 的占位符、`V1`～`V11`、`HealthController`、`web/src/api/http.js` 的空 `baseURL` 与 `createWebHistory`。**仍然没有新增真实启动验证**——本章是操作说明，不是 E2E 证据。

**2026-12-07 修复：`sort=字段,方向` 被 Spring 按逗号拆开，三个列表接口一律 40018** —— 真实后端联调暴露，契约 mock 不暴露（mock 自己 `split(',')`）。
- **现象**：后台「我的文章」「全部文章」「操作日志」一进页面就弹「排序字段或方向不在允许范围内」且列表为空；前台点「最早发布」整页「文章列表加载失败」。#6 默认就带 `sort=updated_at,desc`、#44 默认带 `sort=created_at,desc`，所以后台是两个页面必现。
- **根因**：Spring 默认 `StringToCollectionConverter` 把单个参数值按逗号拆成多项，`@RequestParam List<String> sort` 收到 `["updated_at","desc"]`；`ArticleFilter` / `PublicArticleQuery` / `SortParser` 要求每项都含逗号方向，于是一律抛 `400 SORT_FIELD_INVALID`。**契约没错**（openapi 是 `array + explode:true`，逗号属于值本身），错在绑定层。
- **修复**：`config/WholeValueStringListConverter`（`Converter<String, List<String>>`）让单个参数值保持完整，在 `WebMvcConfig#addFormatters` 注册。重复传参（`sort=a,asc&sort=b,desc`）走 `String[]`→集合，不经过它，契约行为不变；空串仍得到空列表（与改前一致，`?status=` 不会被判 400）。影响面仅 `List<String>`：`tag_ids`（`List<Long>`）、`q` / `keyword` 不受影响；#6 的 `status` 从「逗号也当分隔」变为只认重复传参，与契约 mock 一致。
- **回归测试**：`config/WholeValueStringListConverterTest` 直接调用 MVC 真实解析器 `RequestParamMethodArgumentResolver` + 生产代码的 `addFormatters`，钉住三种形态（单值含逗号、重复传参、空值）。`mvn -o test` 35 项通过（原 32 + 3）。**仍未做真实后端 E2E**：本机 MySQL 有服务但无凭据、Tomcat 10.1 的 `webapps/ROOT` 是 11-22 的旧工程，部署验证留待 M4 收尾。

**2026-12-06 三个 PR 合并 + A 收尾（#31 / #29 / #30）** —— 合并顺序见 Current Phase；冲突只在 `audit/AuditRecord.java`、`audit/AuditWriter.java` 两处，按模块所有者取 H 版。
- **#31 H（common / 留痕 / 操作日志）**：`common/aop` 的 `@OperationLog` + `@Order(1)` 切面 + `@Async` + `REQUIRES_NEW` 写入；`AuditWriter` 补齐 AUD-01～08 与 `actorType`、`relatedApprovalId`、`autoPublish`；`#19` 留痕查询与 `LatestTrailQuery`（窗口函数取最近驳回 / 下架）；`SortParser`、`TimeParam`；`system/` 的 #44 操作日志查询。
- **#29 G（流程状态机 + 用户/角色管理）**：`article/flow/ArticleStateMachine` 承载提交 / 撤回 / 改期；`system/` 的 #33～#37（用户列表、启停、分配角色、角色与权限点只读）。
- **#30 A（公开读）**：`publicapi/` 的 #30 列表（`with_facets`、`q`、排序白名单、标签交集）与 #31 详情；#32 复用 C 的 `ArticleFilter`。树下发只含启用分类。
- **A 收尾（2026-12-06）**：
  - **操作日志覆盖全部写接口**：不再只补 7 处 `TODO(H)`，按 BR-OPLOG-001 一次补齐 AUTH 2、ARTICLE 7、REVIEW 5、MEDIA 1、TAX 8（F 的包）、USER 2（G 的包）。批量接口不填 `targetId`；成功时目标 id 用 SpEL 从返回值取。操作码最长 22，未超 `VARCHAR(24)`。
  - **前端去 mock**：`.env.development` 改 `VITE_USE_MOCK=false`，契约 mock 保留为 `npm run dev:mock`。新增 `web/src/api/contract.test.js`：把 `src/api/*.js` 的请求路径与 `openapi.yaml` 的 `paths` 对账（已做反向验证：改一条契约路径即失败）。这是去 mock 唯一能自动化的部分——字段级对账仍需真实后端。
  - **评审报告** `doc/report/评审报告-M4整合.md`：合并过程、遗留风险、评分表逐项对照。
  - **两轴代码评审后的七处修复**（各自独立提交）：媒体上传 `targetId` 的 SpEL 属性访问；#34/#35 拒绝自操作 40909；#12 撤回删掉「预定时间未到达」的错误前置；#13 改期补 `40902`；`countArticlesByAuthor` 去掉 `deleted = 0`（BR-ROLE-005 是全库唯一要算已删文章的例外）；#30 非正整数 ID 返回 400；#2 注册补 `@OperationLog`（BR-OPLOG-001 的「新增」）。

**2026-12-04 四个评审 PR 合并（#25 / #20 / #24 / #21 + 收尾 #26）** —— 合并顺序由依赖决定：#25 最先（`common/dto` 与 `ArticleRepository` 是 #21 适配层的前提），#20 / #24 与之无文件级冲突，#21 最后。
- **#25 文章模块**（原 #22 的评审项）：`@Version` 落地（XML 里的 `version = version + 1` 保留，两条路径各自只加一次）；`ArticleMapper#selectForUpdate` 行锁；PUT 改为 api-spec §2.3 的顺序（404 → 400 格式 → 409 状态 → 400 内容 → 409 版本）；`@RequestBody(required = false)` + 判空；批量删除的 `null` 条目改为整体 400；`common/dto` 三件套归位。合并前追加修复：`ArticleQueryMapper.xml` 的 `media_usage AS usage` 加反引号（`usage` 是 MySQL 8 保留字，选媒体一步会 500）。
- **#20 媒体**：ISO-BMFF 只认 `M4A/M4B/M4P` brand（去 `mp42`，防 mp4 改名 .m4a）；上传闸门顺序 归属 404 → 参数 400 → 状态 409 → 格式 400；`MediaView` 用 `download_url` / `linked`；`syncReferences` 的 `inlineMediaIds` 必填；退避封顶 1 小时；专用 `mediaTaskScheduler` 按批 200 条扫描；JPEG 去 `jpe`、M4A 去 `audio/aac`；`multipartResolver` 落 `config/WebMvcConfig`。
- **#24 分类标签 + 归属 scope**：两级分类树、标签 CRUD、`ArticleOwnershipInterceptor`（挂在分页插件**之前**，否则 count SQL 会跨归属泄露）。合并前修复：派生表形态不再静默放行（`FROM` / `JOIN` 右项含 `article` 时抛异常，并补 3 条单测）；同级排序的 `parent_id` 指向二级分类改抛 `PARAM_INVALID`；批量数量校验移到去重之后。
- **#21 审核流**：队列 / 审核标准 / 通过 / 驳回 / 下架 / 批量；`port/` 下声明 `ReviewArticleGateway`（G + C）与 `AuditTrailGateway`（H）；AUD-06 改为校验「同一篇文章的本轮 SUBMIT」；`AuditLogEntity.action` 用 `AuditAction` 枚举；`JacksonConfig` 关闭 `ACCEPT_FLOAT_AS_INT`。
- **端口适配（TEAM-ACK，待认领）**：`article/flow/ReviewArticleGatewayAdapter` + `ArticleLockMapper`（G + C）、`audit/AuditTrailAdapter`（H）。没有它们合并后 Spring 上下文装配失败；按 `module-boundaries.md` §4 的「书面 Approve」例外补上，各自独立成提交便于回滚。审核行锁只读 `id / status / scheduled_publish_time / published_at` 四列，不复用 `selectForUpdate`（它返回整行含正文，与 INV-03 / BR-007 冲突）。
- **#26 收尾**：删除 `taxonomy/dto/PageResult` 第三份副本，统一用 `common/dto/PageResult`。

**2026-12-02 代码评审修复（S4～S6）** —— 按评审逐项修复并各自独立提交：
- **跨域协作边界文档**：新增 `doc/context/module-boundaries.md`，把 `AGENTS.md` §5 第 13 条展开为「包 / 文件 / 表」三类边界、跨域调用规则、依赖未就绪时的端口 + 适配与 PR 自查清单；`AGENTS.md` 文档地图与第 13 条已加引用。
- **设计图 PNG 退出跟踪**：`ER图-流程图-架构图/` 下三张导出 PNG 不再被 git 跟踪并加入 `.gitignore`，本地文件保留；图源仍按 `doc/design/README.md` 用 mermaid 维护。
- **S5 留痕异常**：新增 `common/AuditRuleViolationException(ruleCode, message)`（放 `common/` 以满足「common 不依赖业务包」），`AuditWriter` 的 AUD-01～08 校验改为抛它并携带规则编号；`GlobalExceptionHandler` 记录规则号后返回 `500 50000`。
- **提交轮次解析错误**：`{"submission_id":"abc"}` 这类请求体解析失败现落到 `400 40010 SUBMISSION_ID_INVALID`，只认 `submission_id` / `submissionId` 字段，其余反序列化错误仍为 40000 / 40001。
- **立即发布时间校验**：`AuditRecord` 用 `approvePublished` / `approveScheduled` 显式表达发布方式，`AuditWriter` 按 AUD-04 拒绝「立即发布却没有实际发布时间」与「待发布却带了发布时间」。
- **S4 仍未完成**：`@OperationLog` 注解在全仓（含所有远端分支）都不存在，属 H 尚未合入；按 `AGENTS.md` §5 第 13 条不在 `common/` / `audit/` 自造替身，7 处 `TODO(H)` 保留（`ReviewController` 5 个写接口、`ArticleController` 4 个、`AuthController` 登录登出、`MediaController` 上传）。
- **S1～S3 的归属修正（2026-12-03 复核）**：上一轮把 `audit/*`、`common/enums/*` 写成「均符合归属」与事实不符——那些类都在 H 的包里，`article/flow` 的状态机替身也正是 `team-division.md` §3.5 第 11 条点名禁止的形态。现已按「端口 + 适配」落地：审核流在 `article/review/port/` 声明 `ReviewArticleGateway`（G + C 实现）、`AuditTrailGateway`（H 实现），并删除 `article/flow/**`、`audit/**`、`common/enums/{ArticleStatus,AuditAction}.java`、`common/AuditRuleViolationException.java`；`GlobalExceptionHandler` 的 `AuditRuleViolationException` 分支一并撤回。原作者各自的实现转成补丁移交 G、H，由他们作为自己的提交落回（补丁在 `.review-handoff/`，已 gitignore）。2026-12-04 合并时按 TEAM-ACK 恢复并补适配器，见上一条。

**需求基线（历史：v2.5 冻结记录；当前基线为 v2.6，见上文）** —— `CMS-SRS.md` v2.5；`doc/context/project-overview.md` 为背景记录。v2.5 修正六项 P1 复审发现并冻结基线（审核-发布责任与原子性、列表最近驳回/下架展示、正文图片引用与危险协议、留痕字段条件必填、媒体真实格式校验、会话安全基线）。
- 62 条业务规则（10 组）、6 个文章状态、11 条状态迁移路径、5 条禁止路径、1 条全流程不变量、7 类留痕、17 条必须失败的组合
- 测试环境账号口径：内容编辑可注册入口直接注册并立即启用；管理员不开放注册，每库初始化时创建且仅一个；不提供密码找回/邮件验证/自助改密
- 媒体口径：图片 `jpg/jpeg/png/gif/webp` 单文件 5MB（**明确排除 `svg`**）、音频 `mp3/m4a/wav/ogg` 单文件 20MB 走上传、视频**只存 `https` URL**（不限来源域名，禁 HTML/脚本/iframe/嵌入代码，不下载不代理不转码）
- 摘要选填，作者不写即为空，**CMS 不做自动截取**

**对外交付** —— `CMS-SRS.md`（根目录，唯一主文档）
- 37 条功能需求（10 模块）、9 条横切需求、14 条关键需求完整定义、权限矩阵
- 17 条必须失败的组合、27 条越权与边界测试用例、6 条硬性验收底线；§9.2 另覆盖审核轮次、撤回时间边界、公开字段、列表展示语义、媒体格式与协议、会话安全及账号规则
- 用例图与状态机图（Mermaid）、需求追溯矩阵

**架构** —— `doc/context/architecture.md`（646 行）
- 技术栈、存储模型、认证与三道闸门、后台任务模型
- 10 条不变量（每条注明强制在哪一层、违反时被什么抓住）、决策由来追溯表

**2026-09-29 修复：新增第 7 类留痕**
- 到期自动发布此前没有留痕类别：SRS §5.2 #10 与 X-AUDIT-01 都要求它生成留痕，而留痕表只有六类、操作人一栏只有人类角色——这条留痕不是"可以省略"，而是**根本写不进去**
- 已新增第 7 类「到期自动发布」+ BR-AUDIT-004（操作人 `USER`/`SYSTEM` 双主体）；业务规则 52 → 53；留痕表增加"对应迁移路径"列；样例扩为三篇文章以覆盖全部 7 类

**2026-09-29 修复：仓库的半成品改动**
- 仓库当时带着未提交状态：`context/` → `doc/context/` 已暂存重命名，同时 `doc/design/traceability-check.py` 被暂存为删除（HEAD 里仍在）
- 已恢复脚本、完成迁移、同步各处引用（.gitignore、SRS 抬头、project-overview、architecture、本文件）
- 追溯脚本已改造为**派生式**校验（留痕操作人集合 == 状态迁移触发者集合），并拆掉解析里写死的触发者取值。**现已按用户要求暂停使用**，不再是"改完必跑"的关卡

**2026-10-10 文档一致性修正**
- `CMS-SRS.md` 正文六处缺陷修正（追溯脚本重跑 15 项全绿）：§4.4 拒绝口径细化为"角色闸／归属闸 404、状态闸 409、媒体出口一律 404"；§4.5「两处」→「三处」；§7.2 分类 `category_id` 明确必填（删掉"若允许为空"的残留对冲）；FR-ARTICLE-002 可改字段补音频、异常补"未指定分类 400"；§9.3 补 TU-03b 的归类说明；§3.1 范围措辞收紧到当前版本
- `architecture.md` 以 SRS 为主改造：抬头上游改为 SRS，`project-overview.md` 标注为"背景与取舍记录（已降级，不再是规则真源）"；"成功标准 3/4/5"与"核心流程 §1/§9/§10"的引用全部改指 SRS（§9.1 第 1~3 条、§1.4/§4.1.1、§5.2 #10、§8.2 FR-PUBLIC）；脚本状态由"必须重跑"改为"已暂停使用"
- 清掉两处**指向不存在内容**的引用：`architecture.md` 原称"JWT 存 localStorage 方案 `project-overview.md` 已否决"（该文档全文无此内容），改为本文自己的取舍；原称"五组运行结果的完整表见 `progress-tracker.md` 同名小节"（无此小节），已删
- 清掉 README 引用（`project-overview.md` §10.4 与本文件 Completed 各一处）——仓库内从来没有 README，该引用一直是空指针
- 新增 `doc/context/git-standards.md`（现 v1.1，精简版）：按 **Conventional Commits 1.0.0** 列出提交信息格式与规则、类型/范围取值表、提交粒度与分支、`revert` 与历史改写、换行符、`commit-msg` 钩子方案。**历史提交中有 3 条不符合该规范（未改写）**

**2026-11-16 接口草案** —— `doc/api/api-spec.md` + `doc/api/openapi.yaml`（草案 v0.1）
- 8 个模块、31 个接口：统一响应体、错误码、分页、会话与 CSRF、需求追溯、§15 文档冲突与 §16 待确认问题
- 同步新增根目录 `AGENTS.md`，锁定文档优先级、技术栈、不变量与 Git 规范

**2026-11-16 博客前台首版**（`web/`，Vue 3 + Vite + Element Plus）
- 公开首页（分类 / 标签筛选、分页）、文章详情（安全 Markdown 渲染、`/api/media/{id}` 媒体、https 视频内嵌原生播放器）、统一 404
- 契约 mock 以 Vite 中间件实现，只在开发与 `--mode mock` 预览时启用，不进生产构建

**2026-11-16 博客前台完整版**（按 api-spec #30 的 `with_facets` 与 `q`）
- 顶栏分类导航（facets，前 6 个 +「更多」）、`/category/:id` 分类页（不在 facets 里的分类进统一 404）、首页头条（最新发布的一篇）、标签多选侧栏、关于本站
- 顶栏搜索框与 `/search` 搜索页：标题或摘要关键字，可叠加标签；契约 mock 按 `LIKE` 转义语义模拟
- 顶栏「作者登录」只链到预留的 `/login`，登录 / 注册页（F）合入前该路由落到统一 404；未做会话 store、认证 mock 与 `/admin` 占位
- `http.js` 关闭从 Cookie 读取 CSRF 令牌，写请求的令牌拦截器留给 F

**2026-11-16 接口补全**（api-spec 与 openapi.yaml 同步，接口数 31 → 32）
- 公开列表 #30 新增 `with_facets`（分类、标签导航聚合，不受筛选影响）与 `q`（标题 + 摘要关键字，LIKE 转义 `\ % _`）——均为【补充·范围延伸】，见 §15 冲突 7、10
- CSRF 文案改为会话绑定令牌，只经 `GET /api/auth/csrf` 响应体下发，登录 / 登出后重取
- 后台列表项新增 `allowed_actions`（计算口径表）；新增 #32 `GET /api/articles/counts` 按状态计数
- 补时区展示（`+08:00` 原样展示）与驳回 / 下架横幅规则
- §16 问题 1（草稿三项必填，按 SRS）、4（facets）、9（按扩展名认定视频链接）、12（#32）已决

**2026-11-16 架构按 SRS 对齐（api-spec §15 冲突 3～6）**
- §6.1 到期发布去掉 `published_at IS NULL`；INV-07 改为「同周期不覆盖、跨周期更新」
- §6.2 媒体清理改为未关联满 24 小时／60 秒内清理，并覆盖移除、替换、删文
- §5.4 媒体判权补「从未关联」与「已失去全部引用」两类
- §5.1 CSRF 改为会话绑定令牌（当时用 `HttpSessionCsrfTokenRepository`；2026-11-23 起不用 Spring Security，改为自定义 `CsrfInterceptor`，契约不变）

**2026-11-17～23 管理员后台**（`web/`，PR #6、#7 已合入）
- 审核队列与详情、全部文章与下架、留痕时间线、分类与标签管理；路由按角色声明并统一守卫，菜单随会话切换
- 实现说明见 `doc/frontend/admin-console-impl.md`

**2026-11-23 SRS v2.6 补齐课程评分项**（PR #8 追加提交；A 批准方案，D1～D12 全部按推荐）
- SRS：RBAC（`role`/`permission`/`role_permission`，27 个权限点，一人一角色 `user.role_id`）、用户管理（启停、分配角色，至少一个启用管理员）、`@RequiresPermission` AOP 权限闸（仍统一 404）、`@OperationLog` + `sys_operation_log`、两级分类（排序、启停）、批量审核通过 / 下架 / 删除草稿（≤ 50，逐条独立事务）、文章 / 分类 / 标签逻辑删除、多字段排序白名单、MP 自动填充、媒体下载 #43（实验二延续）；90 条业务规则（14 组）、48 条功能需求（本期 46）、33 条越权与边界用例
- 表结构 v2：16 张表、迁移重排为 V1～V11；MySQL 8.4.6 空库重跑 51 项正反例全部通过（schema 附录 A.1；2026-11-23 修订 `ck_oplog_error` 后重跑 52 项，全部通过）
- 接口 v0.2：44 个接口（新增 #33～#44），11 处已有接口改动，7 个新错误码；`openapi.yaml` 经 Redocly lint 通过
- 架构：权限闸改为 AOP 切面、切面顺序（日志 `@Order(1)` 在外）、批量事务边界、系统架构图与鉴权链 mermaid
- 分工：每人表数 A6 B6 C9 D9 E5 F4 G7 H6；B 权限切面 + RBAC、H 日志切面、G 用户管理；后端 PR 改 merge commit（D9）；新增 `doc/ai-log/` 过程记录规范与 `doc/design/README.md` 图清单

**2026-11-23 表结构定稿（折中版，v1，已被 v2 取代）** —— `doc/db/schema.md` + `doc/db/schema-reference.sql`
- 12 张表：`user`、`login_throttle`、`category`、`tag`、`article`、`article_tag`、`media_format`、`media_file`、`media_purge_job`、`reject_category`、`review_standard`、`audit_log`；按 BCNF 论证，保留 4 处受控冗余并写明理由
- 在本地 MySQL 8.4.6 上验证：V1～V9 全部执行成功；49 条应被拒绝的写入全部被拒；6 条"库里放行、靠服务层挡"的写入按设计放行
- api-spec §16 #2、#3、#7、#11、#14 与 §15 冲突 9 结案；新增错误码 `409 40907 VERSION_CONFLICT`

## In Progress

**M4 收尾：真实环境启动验证尚未做（2026-12-06）。** `mvn -o test` 与 `web` 的 vitest / eslint / `vite build` 都通过，但三者都不启动容器、不连库。整条链路（Tomcat 10.1 起 WAR → Flyway 跑到 v11 → 登录 → 公开页 → 写接口 → 操作日志落库）仍未有**一次**真实执行的记录。本机 `LIANG-MySQL` 为 STOPPED、无 Tomcat 10.1；team-division §2.4.1 记录过用临时实例（MySQL 3307 + Tomcat 18081）验证迁移的先例，同样做法可用于 M4 收尾。**2026-12-06 用户明确本次先不部署不测试，留待之后。**

**A 待办（v2.6）**：亲自改写 SRS v2.6 新增章节并填写 `doc/ai-log/A/00-前期文档与前端说明.md`；跟老师确认技术栈名称（D12）。两项都是**只能本人做**的提交物，AI 不代写。

**接口草案待团队确认**：`api-spec.md` §16 共 17 个问题，1、2、3、4、7、9、11、12、14 已决，其余维持暂定处理（#17 是 v2.6 新增：AOP 权限闸后格式 400 先于 404）。

**PR #10 待审**：B 组提交 M0 工程骨架、认证 #1～#5 与 RBAC。健康检查已在 API 规格和 OpenAPI 登记。注册与登录支持完整的 8～64 个 Unicode 码点密码，兼容已有 BCrypt 哈希。

**A 待办（v2.6）**：亲自改写 SRS v2.6 新增章节并填写 `doc/ai-log/A/00-前期文档与前端说明.md`；跟老师确认技术栈名称（D12）。

**E 媒体与任务模块**：PR #20 修复 #13 的 B1～B5 与 S5～S9（`fix/e-media-review`，C + G 审、A 合并）。**S1～S4 仍阻塞**：S1 等 F 的 `ArticleScopeBinder`（归属闸暂由 media 直查 `author_id`）、S2 等 H 的 `@OperationLog`、S3 等 C 接入 `syncReferences`（`null` 现在是 40000）、S4 等 G 的状态机；依赖未就绪期间 PR 保持 Draft（`team-division.md` §3.5 ②）。`doc/ai-log/` 被 `.gitignore` 忽略与「PR 附 ai-log」的约定冲突，待团队定口径。另：#17（已 CLOSED）的 MP3 帧同步 / ADTS-AAC 区分实现更完整，合入 #20 时采纳。

**前端跟进契约变更（A）**：编辑页要在 #9 带上 `expected_version` 并处理 `40907`；mock 同步补 `version` 字段。v2.6 另需：#5 权限列表驱动菜单、分类树、批量操作按钮、用户管理页、操作日志页、下载按钮，#6 排序参数改为 `字段,方向`、`title` 改 `keyword`（api-spec §17）。

**前台联调待后端**：博客前台目前只跑在契约 mock 上；C / E 交付公开接口（含 `with_facets`、`q`）后，按 `web/mock/handlers.test.js` 的用例对一遍真实接口。登录 / 注册页、编辑端由 A 接着做（2026-11-23 起前端全部归 A）。

**接口契约从「文档」变成「可执行检查」（2026-12-02，PR `chore/contract-guardrails`）**：

起因是两次审核暴露同一个结构问题——规范写得很细，但**没有任何东西把代码拉回去对齐**。#13 的 `MediaView` 缺 `download_url`/`linked`，而 `openapi.yaml` 与 `api-spec.md` 两处都写对了，却没有机制发现；#16 在 G 的包里写了状态机替身，因为规范只定义「谁拥有」，没定义「所有者缺席时怎么办」。

本 PR 做了三件事：

1. **`mvn test` 里加两条契约检查**（`src/test/java/com/cmsteamwork/cms/contract/`）：
   - `OpenApiContractTest`：源码里每个 `/api/**` 路由必须在 `openapi.yaml` 的 `paths` 里声明。静态扫描源码，不启动容器、不连库。
   - `AuthzWhitelistTest`：白名单每条登记必须对应真实路由（`/api/public/**` 允许提前登记，其余不许）。堵住「路由改名后白名单留下死条目 → 该路径将来被新建时默认免检」。
   - 两条检查都实测过会失败并指出文件位置（临时加一条未声明路由验证）。
2. **`team-division.md §3.5` 新增第 11 条**：依赖未就绪时只允许「端口 + 适配」（在自己包里声明接口，由对方实现适配）或「显式阻塞不合并」，**禁止在对方包内落替代实现**。唯一例外是对方所有者书面 Approve。
3. **把「建议」改「检查」**：`§3.4` 的「建议不超过 400 行」改为合并条件；`§3.7` 明确契约检查是「暂缓测试」的唯一例外；新增 `.githooks/pre-commit` 与 `.github/workflows/contract.yml`。

**已知局限**：契约检查只覆盖「路由存在性与方法」，不覆盖字段级契约（`required` 列表）。`download_url`/`linked` 那类字段缺失目前仍靠人工。字段级对账需要反射 DTO，留到 M5 接口测试。

**2026-12-05 公开读接口 #30 / #31 / #32（分支 `feat/be-publicapi-read`，待审）** —— 桌面计划文档「#31 完整实现 / #30 完整实现 / #32 计数」的落地：
- **先补契约**：v0.3 的树形 `facets.categories`（§4.7.1 `CategoryNode`）此前只在 `feat/be-publicapi` 分支上、从未合入 `main`；本分支先按同一份内容提交 docs 与前端两个提交，再写后端，避免「后端返树形、`main` 前端按扁平读」的漂移。
- **#30 / #31**：`PublicArticleQuery` 只解析不改变可见性的参数（签名里没有 `status`/`author_id`，是 INV-10 的类型落点）；SQL 里刻意不写 `status = 'PUBLISHED'`，由 F 的 `ArticleScopeBinder`(PUBLIC) + `ArticleOwnershipInterceptor` 追加；`q` 先转义再拼 `%…%`；标签交集 `COUNT(DISTINCT)`；`facets` 树形、只含启用分类、父停用整枝不出现。
- **#32**：复用 C 的 `ArticleQueryService.countByStatus` + `ArticleFilter`，不另写 SQL（X-ISO-03 的「同一结果集」靠同一份条件对象保证）。
- **约定补充（api-spec §11.1、§16-#18）**：空值查询参数按「未传」处理（与契约 mock 一致）；「仅子分类被引用的一级分类是否作为容器出现在导航里」暂定「出现」，待 D / F 复核 `taxonomy/` 时确认。
- **验证**：`mvn -o test` 31 项通过（新增 5 个测试类：参数解析、分类树、XML 可解析、PUBLIC scope 拦截器覆盖、计数一致性）；`web` vitest 106 项、eslint、`vite build` 通过。**未做真实后端联调**：本机 `LIANG-MySQL` 服务为 STOPPED、没有 Tomcat 10.1，故 PR 只附编译与单测记录。

## Next Up

1. **M4 真实环境启动验证**（阻塞评分点「应用可启动」）：起 MySQL + Tomcat 10.1 → Flyway 到 v11 → 登录 → 公开页 → 写接口 → 查 `sys_operation_log` 确认透传。建议沿用 team-division §2.4.1 的隔离实例做法。
2. **G 的到期发布**：提交 / 撤回 / 改期已由 #29 落地，`task/ScheduledPublishGateway` 仍是空壳；`ReviewArticleGatewayAdapter` 与 `ArticleStateMachine` 的职责边界要在 M4 验证时一并确认
3. **C 接入 TAX-03**：`TaxonomyService#lockAndValidateForArticleSave`（`FOR SHARE`）目前无调用方，保存路径仍走无锁的 `ArticleTaxonomyGateway`
4. **B 的三处口径**：`config/WebMvcConfig#multipartResolver`（#20 带入，`config/` 归 B）、`ArticleScopeBinder` 调 `PermissionService` 是否算 AGENTS §5 第 11 条的例外（#24 评审 S3）、`config/FlywayConfig` 的 `baselineOnMigrate(true)` 与 `baselineVersion("11")`（G 带入，会让已有表的库跳过 V1～V11；用空库启动前必须确认）
4b. **B + G 的 `UserService` 口径**：`UserManagementService` 直接注入 B 的 `UserMapper` 写 `user`，与 `module-boundaries.md` §3 第 1 条和 `system/package-info.java` 自己的说法都不一致；要么补 B 的 `UserService`，要么改文档。
5. **公开接口 #30 / #31 / #32 与前端联调**：已在主干；前端开发默认已去 mock，但字段级对账要等真实后端起来（`contract.test.js` 只对路径）
6. 补 `doc/context/ui-context.md`、`code-standards.md`、`ai-workflow-rules.md`（CLAUDE.md 清单里仍指向它们，且路径过时）—— 这 3 个文件在 `doc/context/` 下确实不存在
7. 测试补齐（M5，暂缓）：越权用例、Testcontainers、源码扫描；契约检查目前只覆盖「路由存在性与方法」，字段级对账仍靠人工
8. 非功能需求（性能、并发、可用性、日志监控、定时扫描间隔与失败重试）—— 部分已在 SRS／architecture，仍可补独立小节
9. 回补 `doc/reference/chatgpt-srs-conversation.md` —— **用户已表示暂不处理**

## Open Questions

| # | 事项 | 状态 |
|---|---|---|
| 1 | SRS 转主文档后 `project-overview.md` 的定位 | **已落实：降为背景与取舍记录**，SRS（现 v2.6）为唯一需求基线 |
| 2 | SRS 里**没有**的两块内容怎么处置：**12 步端到端核心流程**、**11 条成功标准（"什么情况算完成"）**——目前只存在于 `project-overview.md` | **仍未处置**。① 定下后 `architecture.md` 已不再引用这两块（改指 SRS §9.1 第 1~3 条与 §1.4/§4.1.1、§8.2），但它们是否并进 SRS 本身仍待定 |
| 3 | 账号来源、密码找回/邮件验证、归属编辑离职后文章改派 | 本期账号来源与登录规则已定，见 SRS §4.1.1；找回、邮件验证不做，改派仍为后续版本 |
| 4 | 本期是否采集邮箱 | SRS v2.5 已明确不采集邮箱、手机号；不作为注册或登录标识 |
| 5 | `.claude/claude.md` 里的清单仍指向旧 `context/` 路径，且列了 3 个不存在的文件、又缺 `git-standards.md` | **需手工更正**（受保护目录，会话内无权修改） |
| 6 | 追溯脚本停用 ⇒ 文档之间再没有自动发现漂移的手段 | 已知代价，用户明示"先不用" |
| 7 | 留痕表里的「改期」是否需要留痕 | 这是推断后补上的（它改变了文章对外可见的时间点），基线已标注待复核，用户尚未明确确认 |
| 8 | 技术栈名称（D12、T9）：报告写"Spring 6 + Spring MVC + MyBatis-Plus（不用 Spring Boot、Spring Security），基于实验二 SSM 升级"能否被老师接受 | 未决，A 跟老师确认（2026-11-23 技术栈已改，见决策记录） |
| 9 | AOP 权限闸后，请求体格式 400 先于权限 / 归属 404（api-spec §16-#17） | 暂定接受，A、B 在 M1 前确认 |
| 10 | `@TableLogic(delval = "id")` 在所用 MP 版本是否生效 | B 在 M0 验证；不行用 `setSql("deleted = id")` |
| 11 | JDK 版本：architecture 写 Java 21，v2.6 方案的部署说明写 JDK 17 | **已决（2026-11-23，T6）**：JDK 21 + Spring Framework 6.2 + Tomcat 10.1 |
| 12 | S1：`article/flow` 的状态机替身仍直接写 `article.status` | **已解决（2026-12-04）**：替身已删除；审核流经 `ReviewArticleGateway`，实现是 `ReviewArticleGatewayAdapter`，落到 C 的 `ArticleRepository.transitionStatus`。G 的完整状态机合入后把适配器并入 `ArticleStateMachine` |
| 13 | TEAM-ACK：`audit/` 的 `AuditRecord` / `AuditWriter` / `AuditLogMapper` / `AuditLogEntity` / `AuditTrailQuery` / `AuditTrailAdapter`（H）与 `article/flow/ReviewArticleGatewayAdapter` / `ArticleLockMapper`（G + C）由 D 在 #21 补上 | **待所有者书面 ack**。按 `module-boundaries.md` §4 的例外条款合入；未 ack 前归属不变，改动走所有者评审 |
| 14 | `ArticleEntity.targetStatus` 式的「审核通过后预定时间仍留在文章上」是否要清空 | **未决**：SRS §5.5 / schema 未明确。现状是立即发布后 `scheduled_publish_time` 保留原值，不影响可见性；若要让 `SCHEDULED` 的语义更干净，应在 G 的状态机里定义 |
| 15 | `PUT /api/categories/sort` 的 `parent_id` 指向二级分类：评审建议改抛 40000，本批已按评审实现 | **已按评审落地**；api-spec §9.4.2 未列 40016，团队若想保留 40016 需改 api-spec |

## Architecture Decisions

### 核心技术决策（均记录被否决的档与理由）

**缓存：完全不引入**（无 Redis / Spring Cache / Caffeine）。
理由不是省事——BR-MEDIA-003 要求下架后媒体**立即**停止匿名访问，任何缓存都会把"立即"悄悄变成"最多 N 秒后"；而这是整份基线里唯一落在**静态资源**而非数据行上的越权面，界面上完全看不出来。已立成有约束力的规定而非"暂不做"：**引入任何缓存之前，必须先显式定义全部失效点（下架、撤回、改期、编辑、删除、审核通过各一处），并把"状态变更必须同步失效缓存"立为一条新不变量。**
否决：Redis 只做会话；公开接口做缓存（BR-SEARCH-003 的"分页总数基于过滤后结果集"会被缓存计数重新打开侧信道）。

**归属隔离：MyBatis-Plus 行级拦截器自动追加 + scope 只有一个设置点**（`ArticleScopeBinder`）。
理由：BR-ISO-003 要求隔离在数据层强制执行、漏一处即漏洞，而读路径有 7 条（列表、筛选、计数、留痕、审核队列、媒体判权、公开接口）——手写条件意味着 7 个地方各可能漏一次，且漏写不报错、代码评审也看不出来。拦截器**只管 SELECT**，写路径收口到 `ArticleRepository` 的少数固定方法，这样"管理员不能改内容"（BR-007）成为结构性事实，而不是一个 scope 配置问题。
否决：每处手写归属条件；`ArticleScope` 作必填参数编译期强制（结构性最强，但所有 Mapper/Service 签名变形，留作升级方向）。

**媒体交付：全部经 Spring 控制器判权后由应用读盘返回**（`/api/media/{mediaId}` 是唯一出口）。
理由：磁盘 `storage/` 不对任何静态资源映射开放，也没有 Nginx 可直达的路径；判权与文章状态实时关联，SRS §9.1 第 3 条的"未公开内容不泄露"才成为可被用例证明的陈述。
否决：Nginx 直托管 + UUID 不可猜路径（"猜不到"不是"不可访问"，与 BR-MEDIA-003 正面冲突）；Nginx `X-Accel-Redirect`（生产标准解，但为性能引入环境复杂度）。
代价：文件 IO 经过 JVM，音频 20MB 会占用请求线程。

**技术栈改为纯 Spring + Spring MVC + MyBatis-Plus，不用 Spring Boot、Spring Security（2026-11-23，决策 T1～T9）。** `web.xml` + Java 配置类、单一 `DispatcherServlet` 容器（T3、T7）；WAR 部署到 Tomcat 10.1（T4）；Flyway 作为 Spring Bean 在启动时迁移（T5）；Spring 6.2 + JDK 21（T6）；认证用 `AuthInterceptor`（每请求按 `user_id` 查状态与角色），CSRF 用 `CsrfInterceptor` 校验会话绑定令牌（T2），BCrypt 只用 `spring-security-crypto`（T1）；#36/#37 移给 G，Jackson / 校验 / 404 映射移给 H（T8）；老师确认待 A 完成（T9）。见 architecture §2.10、§5.1。
理由：更贴合「基于实验二 SSM 整合升级」，答辩可以讲清每个 Bean 怎么装配；认证与 CSRF 自研后，拦截器与 AOP 的分工本身就是课程要展示的 Spring 知识点。
代价：**推翻了下一条里「否决：全自研 Filter + 手写 CSRF」**——会话、CSRF、会话固定这些安全细节要自己写对，写错不报错；没有自动配置，切面、事务、异步漏配会静默失效。对策见 team-division R18、R19（启动时断言 Controller 已被代理、B 的 PR 重点审并附手工验证记录）。

**认证与授权分界（2026-11-23 前的记录；认证一侧已被上一条替换为拦截器）：Spring Security 只管认证 / 会话 / CSRF；授权走自研 AOP**（v2.6 起：权限闸 = `@RequiresPermission` + `PermissionAspect`，归属闸 = scope + MP 拦截器，状态闸 = 状态机条件 UPDATE；v2.5 曾是单一 `AuthzInterceptor`）。
理由：状态闸不适合写成注解表达式，判定一旦散到注解、Service 与框架配置三处，"权限判断只有一处"这个可证明性根基就没了。本项目对外演示的核心恰恰是这套权限模型。
否决：全量 Spring Security；~~全自研 Filter + 手写 CSRF（三样安全细节要自己写对，写错不报错）~~（2026-11-23 被技术栈调整推翻，见上一条）。授权仍只在 AOP 切面判，这一点不变。

**拒绝响应一律 404，且响应体与"资源不存在"逐字节一致。**
理由：若角色闸返 403、归属闸返 404，攻击者仅凭状态码就能分辨"这篇文章存在但不是你的"，等于泄露存在性。**401 只保留给"根本没登录"**——它不携带任何目标资源信息，攻击者从自己的登录态本来就知道自己没登录。

**正文只存 Markdown 原文，绝不存渲染后的 HTML**；后端对正文字段不解析、不渲染、不做消毒——**一旦开始消毒，就等于承认这里可以进 HTML**。视频只存 `https` URL，只做协议校验，不判断链接目标内容。

**调度：`@Scheduled` + 单实例，幂等靠 SQL 不靠调度器。**
每篇文章的发布是一条带完整条件的 UPDATE：`status='SCHEDULED' AND scheduled_publish_time<=now`（2026-11-16 已去掉 `published_at IS NULL`，见 architecture §6.1）。同周期防重复靠"本周期无到期发布留痕"，并由 `audit_log.related_approval_id` 唯一键兜底。整批使用**同一个** `now` 值（应用传入），不用 SQL `NOW()`。
否决 Quartz 与任何"发布任务表"——那会引入第二处任务状态来源，"任务已完成但文章未发布"这类不一致没有业务含义，只会制造排查成本。

**部分不变量不靠代码自觉，而是降级为结构约束**（本项目最有分量的一组决策）：
- `audit_log` 只增不改不删 → 由 Service 层保证：`audit/` 包不对外提供 UPDATE / DELETE 方法，集成测试在 Service / Mapper 层断言。
- 仅"无留痕的草稿"可删 → v2.5 降级为 **`audit_log.article_id` 外键 `ON DELETE RESTRICT`**；**v2.6 改为逻辑删除后外键不再起作用**，改由 Service 显式 `NOT EXISTS` 检查 + `ck_article_deleted`（只有草稿能被标记删除）；对应 Service 不提供物理删除方法。
- `audit_log` 操作人双主体 → 降级为 **CHECK `(actor_type='USER') = (actor_id IS NOT NULL) AND (actor_type='SYSTEM') = (action='AUTO_PUBLISH')`**。外键 `RESTRICT` 的连带结论：只要一个账号还留着任何一条留痕就删不掉 ⇒ 将来实现「账号停用」只有停用一条路，删账号在结构上不可行。这不是新加的规则，是外键自带的。
- 越权测试跑 **Testcontainers 真 MySQL**，不用 H2——CHECK 约束、`ON DELETE RESTRICT`、窗口函数这三样 H2 都不完整实现，在 H2 上跑通证明不了任何事。（选型不变；2026-11-23 起测试整体暂缓到 M5。）

**表结构：16 张表按 BCNF 定稿，约束分两层**（2026-11-23，A 批准折中版 12 张，同日 v2.6 扩为 16 张：RBAC 三表 + `sys_operation_log`；详见 `doc/db/schema.md` §0、§12）。
- 采用：登录失败计数单独建 `login_throttle`（不存在的登录名也要计数，不能挂 `user` 外键）；`media_format` 字典消除 MIME 的传递依赖；驳回类别与审核标准版本建字典表（审核标准从配置项改为表）；枚举存英文代码，不做中英映射；去掉 `article.submitted_at`（由提交留痕派生）；`article.version` 乐观锁 + `expected_version`。
- 简化：`media_purge_job` 只记失败、`@Scheduled` 重试；`audit_log` 只留 3 条关键条件 CHECK，其余条件必填由 `AuditWriter` 校验（AUD-01～08）；自引用外键只做普通外键 + 唯一键，"同文章、同类型"在服务层校验。
- 否决：去掉 `actor_type`（会让 CHECK 写不出来、查询要反推动作）；去掉封面 / 音频外键（改成 V9 单独加）；生成列与函数索引（课程项目里可读性代价大于收益）；`audit_action` 动作字典表。

**分工调整**（2026-11-23，见 `doc/context/team-division.md`）：A 负责全部前端 + 公开读接口 #30/#31/#32 + 契约与合并审核；B～H 全部做后端（B 骨架认证与权限切面 + RBAC、C 文章、D 审核与批量、E 媒体与任务、F 分类标签、G 状态机与提交流程 + 用户管理、H common 与留痕 + 操作日志切面）；每人真实读写 ≥ 3 张表（v2.6：A6 B6 C9 D9 E5 F4 G7 H6）；本阶段不安排测试。

**公开前台范围延伸：分类 / 标签导航与关键字搜索都放进公开列表 #30，不新增匿名接口。**
理由：FR-AUTH-004 限定了匿名可访问入口，新增公开路径就要改这份清单；`with_facets` 与 `q` 只是 #30 的可选参数，匿名面不扩大。facets 只从已发布文章聚合且不带计数，不泄露未公开内容的存在。`q` 只匹配标题与摘要（SRS §3.2 排除全文检索），LIKE 不建索引、不缓存，与「完全不引入缓存」一致。
否决：新增 `GET /api/public/categories`、`/tags`（扩大匿名入口）；前端从已加载列表累积分类标签（第一屏导航不完整）；正文全文检索（超出 SRS 范围且需索引）。

**其它已定**：`user` 不设 email 字段（2026-11-23）；一人一角色用 `user.role_id` 外键而非 `user_role` 关联表（v2.6，D1；多对多会在数据层允许一个账号挂两个角色，与 BR-ROLE-001 直接冲突）；`author_id` 放组合索引首位（归属过滤是每个文章查询的必备条件）；后端按**功能域**分包而非三层（按层分包会让每次改动横跨四个目录）；`security` 不得反向依赖业务包；前端 `views/article` 与 `views/review` **不共享可写组件**（审核页根本没有正文编辑控件，这是 BR-007 的界面层结构性落实，不是目录洁癖）；"每篇取最近一条驳回/下架原因"用 MySQL 8 窗口函数 `ROW_NUMBER() OVER (PARTITION BY article_id ...)`，2 次查询不是 N+1，且子查询的 `article_id IN (...)` 必须用**已过滤、已分页**的当页 id（顺序反了会通过"返回了不属于我的文章的原因"泄露他人内容）。

### 规则层的承重墙（改这些要重新论证）

- **已发布的唯一入口是审核通过**（BR-010）。编辑不能自行发布、管理员不能手动发布、下架不能直连恢复——三条路全堵死，只剩审核。这是权限模型可证明性的根基：只要它成立，"任何未过审内容都不会对外展示"就能被穷举验证。
- **驳回是独立状态**，不是草稿的同义词。理由是状态可见性：编辑必须能从列表一眼分辨"还没写完"与"被打回"，否则会反复提交同一篇稿。
- **编辑之间隔离到文章**，全状态一视同仁，在数据层强制执行（BR-ISO-001~004）。这是整套需求里唯一有技术分量的部分——同角色越权（两个编辑）无法靠隐藏按钮蒙混。
- **已下架不是终态但必须重新过审**；下架原因与驳回意见同为必填（否则编辑面对"已下架"无从下手改什么，这个状态会变成事实上的死状态）。
- **待发布是可纠错窗口，不是锁定态**：可改期（内容未变，原审核结论继续有效）、可撤回（回草稿、结论作废、需重审）。改期的新时间必须晚于当前时间。
- **角色互斥**，一个账号只有一个角色 ⇒ `author ≠ reviewer` 是模型自带的结论，不需要写"禁止自审"的运行时校验——而那类校验漏一处就是漏洞。
- **只做结构化筛选，不做正文检索**；多标签筛选取**交集（AND）**。注意不能写成 `tag_id IN (1,2)`——那是并集语义，会多返回只命中一个标签的文章；须用分组计数或按标签逐个连接，且这套计数要与"过滤后分页"一起处理，否则分页总数会重新变成侧信道。
- **分类是封闭集合（单选，管理员维护）/ 标签是开放集合（多选，编辑可随文创建、扁平无层级）**。这条划分直接决定两个管理页面的权限差异。
- **仅"草稿且无任何留痕"可硬删除**，物理删不留标记。其余五种状态、以及"提交过又被撤回"的草稿一律不可删——因为撤回产生的草稿**是有留痕的**。
- **留痕共 7 类，只增不改不删**，操作人为 `USER`/`SYSTEM` 双主体。

## Session Notes

**协作方式（用户明确偏好）**：一次只问一个问题，给具名选项并标注推荐项与代价；设计阶段要主动质疑而不是迁就。本日的两处岔路都按此走完——视频链接方案四档（用户选"只存 URL 不限域名"，代价是域名白名单这道可证明防线消失、把关集中到人工审核）、图片白名单三档（用户选"jpg/jpeg/png/gif/webp @ 5MB 且排除 svg"）。
一条相关的判断已被验证有效：客户原话"视频链接由管理员审核"被当场驳回——它防的不是同一件事，审核是一次性的人工判断、审的是一串 URL 字符串，而链接目标事后可变，审核记录不会跟着变。

**仓库很脆弱，每次实质性改动后主动提交，不要等用户说。** 用户在 IntelliJ 里做变基/还原等操作会重写工作区，已出过两次：
- **2026-09-29 10:44—10:48 仓库被清空**：交互式变基丢弃了当时含 `CMS-SRS.md` 与 project-overview.md 的那次提交，随后 `Revert "create project"` 撤销初始提交，`git ls-files` 归零，全部工作文件沦为未跟踪。**根因不是那次变基，而是此前所有工作文件从未被提交过**——git 只能恢复到"被提交过"的粒度。已恢复。
- **同日另一处半成品改动**（`context/` 迁移 + 脚本被暂存删除），见 Completed。
- 教训：接手时先看 `git status` 的**暂存区**（第一列的 `D`/`R`），不要只看工作区。
- 该仓库**有远程** `origin`（`git@github.com:LIANGZH-RT/CMS-TeamWork.git`），但 `origin/main` 只停在初始提交，本地领先的提交都未推送，所以现在改写历史仍是安全的；**一旦推送，改写就变成需要强推（`--force-with-lease`）的操作**，本节的"安全"前提随之消失。另外 `.git` 在挂载点上不允许直接 unlink，删除 `index.lock` 或临时对象需先申请删除权限（本日提交时被 `index.lock` 卡过一次，已处理）。
- 本文件**不记提交号**：本仓库历史会被变基／改写（2026-10-10 一次 `amend` 就把已写下的哈希作废了），哈希留不住，记了反而变成悬空引用。
- 历史里那条 `Revert "create project"` 是事故残留，**不是有人故意清空项目**。

**文件清单**：`CMS-SRS.md`（根目录，**唯一主文档**）；`AGENTS.md`；`doc/api/`（api-spec + openapi）；`doc/context/` 下 6 份（project-overview / architecture / progress-tracker / git-standards / team-division / module-boundaries）；`doc/db/`（schema + schema-reference.sql）；`doc/ai-log/`（AI 过程记录）；`doc/design/README.md`（设计图清单）；`doc/design/traceability-check.py`（已暂停使用）；`doc/reference/chatgpt-srs-conversation.md`（**缺失**）。
已删除、不要再引用：`doc/requirements/*.md`、`doc/design/database-design.md`。

**仍未恢复**：`doc/reference/chatgpt-srs-conversation.md`（需求原始输入归档，18 轮）。多个文档仍引用它，但它从未出现在任何一次提交历史里。它是"这条规则当初为什么这么定"的最终依据——缺了它，后续任何规则复核都只能靠现有文档自证，而现有文档自证恰恰是今天两处缺口得以长期存在的条件。**用户已表示暂不处理。**

**v1 中被作废的结论（不要重新捡起）**：四级角色（访客/注册用户/编辑/管理员）→ 收缩为编辑+管理员两级；注册用户自助注册与投稿 → 取消；邮件验证与密码找回 → 取消（`MailSender` 抽象已于 2026-09-29 删除，注意它从来不是代码，仓库里没有一行邮件代码）；"审核通过即发布、无定时发布" → 改为按 `scheduled_publish_time` 自动发布并新增「待发布」状态。

**两条固定的过程检查项（本项目的教训）**：
1. **凡规则指向一份清单，先问这份清单从哪里派生。** 若答案是"人手抄的"，它迟早会漏，而且漏了不报错。本日两处缺口形状完全相同：规则指着一份从未存在或早已漏项的清单（图片白名单、留痕类别），而清单在两份文档里各抄一份、彼此吻合，看上去反而更自洽——**副本之间的一致性，证明不了任何一个副本的完整性。**
2. **把规则落成具体取值或表结构时做一致性检查**，光看文字看不出来。白名单缺口是"给字段填取值"时被逼出来的；BR-DEL 与 BR-PUB 的冲突是"把外键设为 `ON DELETE RESTRICT`"时暴露的。另有一例：写 v2 基线时把来源对话已确认的"创建、编辑、删除和发布"改写成"创建、编辑、保存、审核到发布"，**丢了一条已确认能力**，复核归档原文时才发现——改动措辞时会掉东西。

**`CLAUDE.md` 的路径不对**：它要求"更新 `context/progress-tracker.md`"，但文件已在 `doc/context/`；且它列的 6 个文件里有 3 个不存在。需手工更正。
