# 进度与决策记录

> 本文件是**当前状态快照**，不是流水账：只回答"现在在哪、接下来做什么、为什么这么定"。
> 每次实质性改动后更新对应小节。逐条变更历史见 git 提交记录——本文件**不保留历史副本**，因为同一份事实存两份、两份互相吻合，已经在本项目里造成过两次漏项。
> 路径：`doc/context/progress-tracker.md`（2026-09-29 起从 `context/` 迁入）

---

## Current Phase

**后端 M0 已完成、M1 进行中（2026-11-29，PR #10 合入）；前端已完成（PR #6/#7/#9 合入），尚未与真实后端联调。**

`src/` 已有 B 的 M0 骨架与认证：WAR 在 Tomcat 10.1 启动、`DataSource` 连通、Flyway 启动时迁移、`GET /api/health`、`AuthInterceptor`（401）/ `CsrfInterceptor`（403）、认证 #1～#5、RBAC 三表与 `@RequiresPermission` 权限切面及启动覆盖检查。Flyway 迁移目前只有 `V1`～`V3`（`role`/`permission`/`role_permission`、`user`、`login_throttle`），`V4`～`V11` 由各表所有者补；`article/`、`taxonomy/`、`media/`、`audit/`、`publicapi/`、`task/`、`system/` 仍是空包。`web/` 前端已完成（公开前台、登录 / 注册、编辑端、管理端与用户 / 角色权限 / 操作日志页），开发期由契约 mock 供数。分工见 `doc/context/team-division.md`。

**2026-09-29 方向调整：`CMS-SRS.md` 转为主文档。** 此前的方向是绕的——SRS 抬头写"导出版本、请勿直接修改，内容的唯一事实来源为 `doc/context/project-overview.md`"，而 project-overview 又反过来写"发生表述冲突时以 SRS 为准"。两头互相指认，谁也定不了谁是源。

**当前需求基线：`CMS-SRS.md` v2.6（2026-11-23，在 v2.5 冻结基线上补齐课程评分项：RBAC、AOP 权限与操作日志、多级分类、批量、逻辑删除、媒体下载）。** SRS 已明确为唯一对外交付主文档；`project-overview.md` 仅为背景与取舍记录。内部架构和旧记录不得覆盖当前 SRS 的规则。

## Current Goal

按 `doc/context/team-division.md` §4 推进后端 M1～M4。M1 剩余：F 的归属 scope 与 `ArticleOwnershipInterceptor`（`WebMvcConfig` 里已留注册位置）、H 的 `AuditWriter` 与操作日志切面 / #44、F 的两级分类与标签 #20～#27/#38/#39；同时各表所有者补 `V4`～`V11`，H 的 `common/` 已完成、Jackson 与校验器已由 B 装配。M1 之后按 M2 文章与媒体、M3 审核与发布、M4 公开接口与联调推进。本阶段不安排测试（§3.7）。A 的 #30/#31/#32 排在 M4，依赖 F 的 scope 与 C 的 `ArticleFilter`；当前可做的是 M1 的前端联调（B 的 #1～#5 已在 `main`）与契约收口。v2.6 新增章节由 A 用自己的话改写定稿（`doc/ai-log/README.md`）。

## Completed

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
- 实现说明见 `web/src/views/review/`、`web/src/views/taxonomy/` 与 `web/README.md`（原 `doc/frontend/` 的规划与实现文档已于 2026-11-30 删除，内容以代码为准）

**2026-11-23 SRS v2.6 补齐课程评分项**（PR #8 追加提交；A 批准方案，D1～D12 全部按推荐）
- SRS：RBAC（`role`/`permission`/`role_permission`，27 个权限点，一人一角色 `user.role_id`）、用户管理（启停、分配角色，至少一个启用管理员）、`@RequiresPermission` AOP 权限闸（仍统一 404）、`@OperationLog` + `sys_operation_log`、两级分类（排序、启停）、批量审核通过 / 下架 / 删除草稿（≤ 50，逐条独立事务）、文章 / 分类 / 标签逻辑删除、多字段排序白名单、MP 自动填充、媒体下载 #43（实验二延续）；90 条业务规则（14 组）、48 条功能需求（本期 46）、33 条越权与边界用例
- 表结构 v2：16 张表，迁移重排为 V1～V11。验证记录见 `doc/db/schema.md` 附录 A.1（该文件自 2026-11-24 起只保留在本地、不入库；仓库内可依据的是已合入的 `V1`～`V3` 与 `doc/db/schema.md` 的历史版本）。
- 接口 v0.2：44 个接口（新增 #33～#44），11 处已有接口改动，7 个新错误码；`openapi.yaml` 经 Redocly lint 通过
- 架构：权限闸改为 AOP 切面、切面顺序（日志 `@Order(1)` 在外）、批量事务边界、系统架构图与鉴权链 mermaid
- 分工：每人表数 A6 B6 C9 D9 E5 F4 G7 H6；B 权限切面 + RBAC、H 日志切面、G 用户管理；后端 PR 改 merge commit（D9）；新增 `doc/ai-log/` 过程记录规范与 `doc/design/README.md` 图清单

**2026-11-23 表结构定稿（折中版，v1，已被 v2 取代）** —— `doc/db/schema.md` + `doc/db/schema-reference.sql`
- 12 张表：`user`、`login_throttle`、`category`、`tag`、`article`、`article_tag`、`media_format`、`media_file`、`media_purge_job`、`reject_category`、`review_standard`、`audit_log`；按 BCNF 论证，保留 4 处受控冗余并写明理由
- 在本地 MySQL 8.4.6 上验证：V1～V9 执行成功，结构约束验证见 `doc/db/schema.md` 附录 A.2（该文件只在本地，见上一条）。另有 6 条由 Service 校验的写入按设计被数据库接受。
- api-spec §16 #2、#3、#7、#11、#14 与 §15 冲突 9 结案；新增错误码 `409 40907 VERSION_CONFLICT`

## In Progress

**后端 M0 与 M1 前半段已合入（PR #10，2026-11-29）**：B 的工程骨架、认证 #1～#5、RBAC 三表与 `@RequiresPermission` 权限切面及启动覆盖检查；`V1`～`V3` 已随 `main` 提供，`doc/be/b-auth-runbook.md` 记录了 18 项安全基线的验证结果。

**接口草案待团队确认**：`api-spec.md` §16 共 17 个问题，1、2、3、4、7、9、11、12、14 已决，其余维持暂定处理（#17 是 v2.6 新增：AOP 权限闸后格式 400 先于 404）。

**A 的后端 #30/#31/#32 待 F 的 scope 与 C 的 `ArticleFilter`**：`publicapi/` 与 `article/` 仍是空包；`/api/public/**` 已在 B 的 `AuthzWhitelist` 登记为匿名入口，但 `ArticleScopeBinder`（`WebMvcConfig` 第 65 行 TODO(F)）尚未实现，公开接口的 `status = 'PUBLISHED'` 强制条件没有落点。

**A 待办（v2.6）**：亲自改写 SRS v2.6 新增章节并填写 `doc/ai-log/A/00-前期文档与前端说明.md`；跟老师确认技术栈名称（D12）。

**前端跟进契约变更（A）**：v2.6 的前端部分已随 PR #9 落地（权限点驱动菜单、分类树、批量操作按钮、用户管理页、操作日志页、下载按钮、`sort=字段,方向`、`title` → `keyword`、编辑页 `expected_version` 与 `40907`），M1 认证链路已与真实后端联调通过。**契约收口已定（2026-11-30，A）**：`facets.categories` 统一为树形 `CategoryNode[]`（api-spec §4.7.1，v0.3），依据 SRS FR-PUBLIC-001「分类导航只返回启用分类树」；**前端 `web/src/api/public.js` 的 `pickFacets` 仍在按扁平结构投影，需要跟着改**（见 Next Up）。

**联调待后端**：博客前台、编辑端与管理端都只跑在契约 mock 上。**M1 认证链路已于 2026-11-30 与真实后端联调通过**（隔离实例：MySQL 8.0.45 @3307 + Tomcat 10.1.54 @18080 + `vite --port 5174`，`VITE_USE_MOCK=false` 代理到真实后端）：
- 注册（带 CSRF 201 / 不带 403 40300）、登录（200，`JSESSIONID` 轮换）、`#5` 返回编辑 14 / 管理员 20 个权限点，与 `b-auth-runbook.md` §6.1 一致；
- 前端：`/login` 表单登录后按角色跳到 `/admin/my-articles`，侧栏只显示该权限点允许的项；`/register` 注册后回到登录页，账号落库（`username` 统一小写）；登出后 `/api/auth/me` 401、前台公开列表回到 `#30` 未实现的 404；
- 404 收口：编辑调 `#33`/`#44` 返回 `404 40400`，与「资源不存在」逐字节一致；不存在的 `/api/nope` 匿名访问也是 `404 40400`（不是 401）；
- 未实现接口的表现符合预期：`#6`/`#32`/`#30`/`#31` 均返回 `404 40400`，前端提示「资源不存在」且不白屏——这些页面要等 C 与 A 自己的接口。

博客前台要等 A 的 #30/#31（依赖 F 的 scope 与 V4～V7 的表），编辑端要等 C，管理端要等 D/G/H。

## Next Up

1. 后端 M1：F 的归属 scope 与 `ArticleOwnershipInterceptor`、分类标签 #20～#27/#38/#39；H 的 `AuditWriter`、操作日志切面与 #44；各表所有者补 `V4`～`V11`（`team-division.md` §4）。MP `@TableLogic(delval = "id")` 的 M0 验证项**仍未见结论**：`src/` 里目前没有任何 `@TableLogic` 实体（`article`/`category`/`tag` 尚未建），要等 C、F 建实体时一并实测，不行就用 `setSql("deleted = id")`
2. §16 剩余暂定项（#5、#6、#8、#10、#13、#15、#16）按暂定处理实现，有异议再开 Issue；#17（格式 400 先于权限 404）按暂定接受，A、B 在 M1 内确认
3. ~~契约收口：`facets.categories` 树形 / 扁平的矛盾~~ **已决（2026-11-30，v0.3）**：树形，见 api-spec §4.7.1。**剩余动作在前端**：`web/src/api/public.js` 的 `pickFacets`、`web/src/stores/taxonomy.js`、`web/src/components/CategoryPills.vue` 与 `web/mock/handlers.js` 的 `publicFacets()` 都要改成树形（导航按一级分类展示、子分类进入 `/category/:id` 后的筛选沿用 `category_id` 含子分类的语义）
4. 补 `doc/context/ui-context.md`、`code-standards.md`、`ai-workflow-rules.md`（CLAUDE.md 清单里仍指向它们，且路径过时）
5. 测试补齐（M5，暂缓）：越权用例、Testcontainers、源码扫描
6. 非功能需求（性能、并发、可用性、日志监控、定时扫描间隔与失败重试）—— 部分已在 SRS／architecture，仍可补独立小节
7. 回补 `doc/reference/chatgpt-srs-conversation.md` —— **用户已表示暂不处理**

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

**业务不变量与结构约束**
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
- 该仓库有远程 `origin`（`git@github.com:LIANGZH-RT/CMS-TeamWork.git`），且 `origin/main` 一直在被推送（2026-11-29 已合入 PR #10），**已推送的历史不得改写**；要改写只能 `--force-with-lease` 并事先通知协作者。下面这条"安全改写"的前提已经失效，保留作历史记录。另外 `.git` 在挂载点上不允许直接 unlink，删除 `index.lock` 或临时对象需先申请删除权限（本日提交时被 `index.lock` 卡过一次，已处理）。
- 本文件**不记提交号**：本仓库历史会被变基／改写（2026-10-10 一次 `amend` 就把已写下的哈希作废了），哈希留不住，记了反而变成悬空引用。
- 历史里那条 `Revert "create project"` 是事故残留，**不是有人故意清空项目**。

**文件清单**：`CMS-SRS.md`（根目录，**唯一主文档**）；`AGENTS.md`；`doc/api/`（api-spec + openapi）；`doc/context/` 下 5 份（project-overview / architecture / progress-tracker / git-standards / team-division）；`doc/be/b-auth-runbook.md`（B 的部署与验证手册）；`doc/design/README.md`（图清单）；`doc/design/traceability-check.py`（已暂停使用）。**不入库、只在本地保留**（`.gitignore` 自 2026-11-24 起忽略）：`doc/db/`（schema + schema-reference.sql）、`doc/ai-log/`（AI 过程记录）、`doc/report/`（结题报告）；`doc/reference/chatgpt-srs-conversation.md`（**缺失**，见下）。
已删除、不要再引用：`doc/requirements/*.md`、`doc/design/database-design.md`。

**仍未恢复**：`doc/reference/chatgpt-srs-conversation.md`（需求原始输入归档，18 轮）。多个文档仍引用它，但它从未出现在任何一次提交历史里，也不在 2026-11-24 那次「移出版本库」的清单里（当时移出的只有 `doc/db/`、`doc/ai-log/`、`doc/report/`）。它是"这条规则当初为什么这么定"的最终依据——缺了它，后续任何规则复核都只能靠现有文档自证，而现有文档自证恰恰是今天两处缺口得以长期存在的条件。**用户已表示暂不处理。**

**v1 中被作废的结论（不要重新捡起）**：四级角色（访客/注册用户/编辑/管理员）→ 收缩为编辑+管理员两级；注册用户自助注册与投稿 → 取消；邮件验证与密码找回 → 取消（`MailSender` 抽象已于 2026-09-29 删除，注意它从来不是代码，仓库里没有一行邮件代码）；"审核通过即发布、无定时发布" → 改为按 `scheduled_publish_time` 自动发布并新增「待发布」状态。

**两条固定的过程检查项（本项目的教训）**：
1. **凡规则指向一份清单，先问这份清单从哪里派生。** 若答案是"人手抄的"，它迟早会漏，而且漏了不报错。本日两处缺口形状完全相同：规则指着一份从未存在或早已漏项的清单（图片白名单、留痕类别），而清单在两份文档里各抄一份、彼此吻合，看上去反而更自洽——**副本之间的一致性，证明不了任何一个副本的完整性。**
2. **把规则落成具体取值或表结构时做一致性检查**，光看文字看不出来。白名单缺口是"给字段填取值"时被逼出来的；BR-DEL 与 BR-PUB 的冲突是"把外键设为 `ON DELETE RESTRICT`"时暴露的。另有一例：写 v2 基线时把来源对话已确认的"创建、编辑、删除和发布"改写成"创建、编辑、保存、审核到发布"，**丢了一条已确认能力**，复核归档原文时才发现——改动措辞时会掉东西。

**`CLAUDE.md` 的路径不对**：它要求"更新 `context/progress-tracker.md`"，但文件已在 `doc/context/`；且它列的 6 个文件里有 3 个不存在。需手工更正。
