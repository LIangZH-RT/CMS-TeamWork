# 跨域协作与归属边界

| 项 | 内容 |
|---|---|
| 作用 | 回答「这个改动能不能由我做」，把「越界」的判定写成可检查的规则 |
| 依据 | `AGENTS.md` §4、§5 第 13 条；`doc/context/team-division.md` §1.3、§2.4.1、§3.5 第 11 条；`doc/context/architecture.md` §3.1 |
| 变更 | 包、文件或表的负责人变化时，先改 `team-division.md`，再同步本文 |

> 一句话：**包、文件、表都有唯一负责人；跨域只能调用对方公开的 Service 接口；对方缺席时用「端口 + 适配」或阻塞，不得在对方包里造替身。**

---

## 1 三类边界

| 边界 | 判定对象 | 归谁定 |
|---|---|---|
| 包 / 文件边界 | 某个 `.java`、`.xml`、`.vue` 能不能由我新增或修改 | `team-division.md` §2.1 的「包」条 |
| 表边界 | 某张表的结构、写入、读取方式 | `team-division.md` §1.1、§1.3（每表一个所有者） |
| 调用边界 | 跨域时能不能直接用对方的类或 Mapper | `team-division.md` §3.5 第 1、2 条 |

## 2 包与文件的负责范围

后端包根为 `com.cmsteamwork.cms`，按功能域分包（`architecture.md` §3.1）。责任人以 `team-division.md` §2.1 为准，速查如下：

| 包 / 目录 | 负责人 | 说明 |
|---|---|---|
| `config/`、`auth/` | B | 工程骨架、认证、会话与 CSRF |
| `security/` | B 与 F 按文件划分 | 权限注解、切面、启动检查归 B；归属 scope 与 `ArticleOwnershipInterceptor` 归 F（不按目录整体归属） |
| `article/`（根与内容写路径） | C | 文章 CRUD、`ArticleRepository` 的保存 / 删除、`ArticleFilter` |
| `article/flow/` | G | 状态机与 `ArticleRepository.transition*` 方法 |
| `article/review/` | D | 审核队列、审核动作、批量审核 |
| `taxonomy/` | F | 分类、标签、`article_tag` |
| `media/`、`task/` | E | 媒体上传 / 出口、到期发布与清理任务 |
| `audit/` | H | `AuditWriter`、留痕查询、`@OperationLog` 切面 |
| `common/` | H | 响应体、错误码、全局异常、枚举、Jackson / 校验装配 |
| `publicapi/` | A | 公开只读接口，不能被任何后台包依赖 |
| `system/` | G | 用户管理、角色与权限点只读 |
| `web/` 前端 | A | 页面、路由、状态与接口调用 |

`article/` 是一个包内的子包划分，**子包之间同样按上面的负责人执行**：C 不替 G 写状态机，G 不替 D 写审核动作，D 不替 C 写内容字段。`security/` 是唯一按文件而非按目录划分的包，改动前先看 `team-division.md` §2.1 中 B、F 的具体条目。

## 3 跨域调用规则

1. **只能调用对方公开的 Service 接口**，不得直接注入或调用对方的 `Mapper`、`Entity` 之外的内部实现类。
2. **写操作必须经过表所有者的 Service**（例如 G 改 `article.status` 经 C 的 `ArticleRepository`，D / E / G 写留痕经 H 的 `AuditWriter`，C 写 `article_tag` 经 F 的 `TaxonomyService`）。
3. **只读联表**可以写在本模块的 Mapper XML 里，但只限 `SELECT`，并在 PR 描述里 @ 表所有者；不得因此顺带写入。
4. **不得在对方负责的包里新增类、接口或 Bean**，即使注释写了「临时」「以对方版本为准」——注释不构成授权，合并后它就是所有人的事实。
5. **不得复制对方的类到自己包里**形成双重定义；需要什么形状，在自己的包里声明端口接口，由对方实现或适配。
6. **不得对别人的表写 `ALTER` 或新增迁移**；结构变更由所有者在自己的 PR 里执行（`team-division.md` §1.3 第 2 条）。
7. **`security/` 不得依赖业务包，`publicapi/` 不得被后台包依赖，`common/` 不得依赖业务包**（`architecture.md` §3.1）。

## 4 依赖尚未合入时

按 `team-division.md` §3.5 第 11 条执行，只有两种做法：

| 做法 | 要求 |
|---|---|
| ① 端口 + 适配 | 在自己的包里按「我需要的形状」声明接口，由对方实现 / 适配；依赖方向始终是「对方 → 我」 |
| ② 显式阻塞 | PR 保持 Draft，写明阻塞于哪个 PR，等对方合入后再继续 |

**唯一例外**：对方模块所有者在 PR 里书面 Approve 该替代实现，并且它单独成一个提交便于回滚。没有书面 Approve，就按 ① 或 ② 走。

## 5 与 AGENTS.md 的对应

- `AGENTS.md` §4「代码结构约定」定义包根与分包方向，本文第 2 节是它的责任人版本。
- `AGENTS.md` §5 第 13 条「依赖未就绪时用端口 + 适配」是本文第 4 节的规则来源；违反它同时视为违反 `AGENTS.md`。
- `AGENTS.md` §5 第 2 条（归属隔离在数据层）、第 11 条（权限只在切面判）分别约束 `security/` 与 Controller 的改动位置，不因「只是加一行」而放宽。

## 6 PR 自查清单

提交前逐条确认，任一条为「否」就说明越界：

1. 我改的每个文件，负责人都能在 `team-division.md` §2.1 里找到我，或我已拿到对方所有者的书面 Approve。
2. 我没有 import 或注入对方的 Mapper；跨域调用走的是对方公开的 Service 接口。
3. 我写入了某张表，且写入经过该表所有者的 Service。
4. 我只读联表时，SQL 只有 `SELECT`，且已在 PR 里 @ 表所有者。
5. 我没有在对方包里新增「临时替身」，也没有复制对方的类。
6. 我没有修改别人的迁移或表结构。

审核人发现越界时直接退回，不进入功能讨论；需要例外时，由对方所有者在本 PR 里书面 Approve 后再继续。
