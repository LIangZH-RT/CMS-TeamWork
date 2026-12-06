# H 的 IDEA 运行与数据库面板配置说明

> 适用：IntelliJ IDEA Ultimate 2025.1 + JDK 21 + Tomcat 10.1 + MySQL 8。
> 本文只记录**本机怎么跑起来**，不改变项目契约。项目规则见 `AGENTS.md`。

## 0 为什么不把 `.idea/` 提交进仓库

`AGENTS.md` §9 明确要求不要提交 IDE 本地配置。本机已经配置好的
`.idea/misc.xml`、`.idea/dataSources.xml`、`.idea/runConfigurations/` 都只保留在本地，
不进入 Git。本文是可复现的替代说明。

## 1 项目 SDK

`File → Project Structure → Project`：

- SDK：**21**（Oracle OpenJDK 21.0.8）
- Language level：**21**

如果 IDEA 里所有 Java 文件飘红、`jakarta.servlet` 找不到，先确认这里不是 `<No SDK>`。

## 2 Tomcat 10.1 运行配置

必须用 **Tomcat 10.1**。`D:\tomcat9` 是 Tomcat 9，Spring 6 会报
`javax.servlet` / `jakarta.servlet` 类找不到。

`Run → Edit Configurations → + → Tomcat Server → Local`：

| 项 | 值 |
|---|---|
| Application server | Tomcat 10.1.52（IDEA 里已注册） |
| Deployment | `CMS:war exploded` |
| Application context | `/` |
| 端口 | 8081（本机 8080 已被另一个实例占用时） |
| Before launch | Make + Build Artifacts |

启动后访问：

```text
http://localhost:8081/api/health
```

返回 `200` 且 `database=UP` 即成功。

## 3 IDEA Database 面板

`View → Tool Windows → Database`，或用 `Ctrl+Shift+A` 搜 `Database`。

数据源：

| 项 | 值 |
|---|---|
| Driver | MySQL（不是 AWS Aurora MySQL） |
| Host | `localhost` |
| Port | `3306` |
| Database | `cms` |
| User | `root` |
| Password | 本机 MySQL 口令（课程环境为 123456） |
| URL | `jdbc:mysql://localhost:3306/cms` |

第一次连接会弹密码框，勾选 **Save password**。

如果之前建成了 `AWS Aurora MySQL`，会报：

```text
java.lang.ClassNotFoundException: software.amazon.jdbc.Driver
```

处理：右键数据源 → Properties → Driver 改成 **MySQL**，URL 改成
`jdbc:mysql://localhost:3306/cms`，重新 Test Connection。

连上后展开 `cms → Tables`，应看到 16 张业务表 + `flyway_schema_history`。

## 4 常见报错对照

| 现象 | 原因 | 处理 |
|---|---|---|
| `jakarta.servlet` / `javax.servlet` 找不到 | 用了 Tomcat 9 | 换 Tomcat 10.1 |
| `数据库口令未配置` | 没有 `CMS_DB_PASSWORD` | 设置用户环境变量后重启 IDEA |
| `Unknown database 'cms'` | 没建库 | 执行 `CREATE DATABASE cms ...` |
| `software.amazon.jdbc.Driver` 找不到 | 数据源选成 AWS Aurora | Driver 改成 MySQL |
| 所有 Java 文件飘红 | Project SDK 为空 | Project Structure → SDK 21 |

## 5 本机环境变量

`application.properties` 只有占位符，口令不写进仓库：

```powershell
CMS_DB_URL=jdbc:mysql://127.0.0.1:3306/cms?useUnicode=true&characterEncoding=utf8&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=false&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
CMS_DB_SCHEMA=cms
CMS_DB_USER=root
CMS_DB_PASSWORD=<本机口令>
CMS_STORAGE_ROOT=D:\cms-storage
```

设为 Windows 用户环境变量后，**重启 IDEA** 才会继承。
