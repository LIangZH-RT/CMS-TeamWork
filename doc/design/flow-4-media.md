# 流程图 4：媒体上传（校验、落盘、关联）与下载判权

> 所有者：E（media/），审核 C。对应 `doc/design/README.md` #6。
> 代码核对：`MediaService.upload`（上传）、`MediaAccessPolicy.loadAndCheckReadable`（下载判权，#29/#43 共用）。
> 拒绝不泄露存在性：归属闸 / 权限闸失败一律 404，响应体与「资源不存在」逐字节一致（INV-09）。
> 「管理员」在代码里由 `article:read:all` 权限点判定，不是 `Role.ADMIN`（arch §5.3），图中按权限点标注。

## 4.1 上传：POST /api/articles/{id}/media（#28）

```mermaid
flowchart TD
    A[POST /api/articles/{id}/media<br/>multipart: usage + file] --> B{已登录?<br/>AuthInterceptor}
    B -- 否 --> R1[401 未登录]
    B -- 是 --> C{权限闸<br/>media:upload}
    C -- 否 --> R2[404 资源不存在]
    C -- 是 --> D[查文章归属与状态]
    D --> E{文章存在 未删除<br/>且作者是本人?}
    E -- 否 --> R2
    E -- 是 --> E2{usage / file 合法?}
    E2 -- 否 --> R6[400 参数非法]
    E2 -- 是 --> F{状态 ∈ DRAFT/REJECTED/UNPUBLISHED?}
    F -- 否 --> R3[409 状态冲突]
    F -- 是 --> G[魔数判定真实格式<br/>MediaMagicDetector]
    G --> H{格式在 media_format 白名单?}
    H -- 否 --> R4[400 不支持的格式]
    H -- 是 --> I{用途与格式大类匹配?<br/>图片↔IMAGE 音频↔AUDIO}
    I -- 否 --> R4
    I -- 是 --> J{大小 ≤ 上限?<br/>图片 5MB / 音频 20MB}
    J -- 否 --> R5[400 文件过大]
    J -- 是 --> K{声明的 Content-Type / 扩展名<br/>与真实格式一致?}
    K -- 否 --> R4
    K -- 是 --> L[生成 storage_key = UUID]
    L --> M[StorageService 落盘<br/>{cover|inline|audio}/{key}.{ext}]
    M --> N[写 media_file 行<br/>linked_at = NULL]
    N --> O[201 返回 media 信息]
```

要点：严格「先校验 → 再落盘 → 后写行」；任一校验失败都不落盘、不建资源记录。

## 4.2 下载判权：GET /api/media/{id}（#29）与 /{id}/download（#43）

```mermaid
flowchart TD
    A[GET /api/media/{id}<br/>或 /{id}/download] --> B[selectAccessRow 查媒体行<br/>+ 关联文章状态/作者]
    B --> C{媒体行存在?}
    C -- 否 --> R[404 资源不存在]
    C -- 是 --> D{文章存在 且 未逻辑删除?}
    D -- 否 --> R
    D -- 是 --> E{linked_at 非空<br/>且文章 = PUBLISHED?}
    E -- 是 --> OK[允许访问]
    E -- 否 --> F{当前用户是作者本人<br/>或持有 article:read:all?}
    F -- 是 --> OK
    F -- 否 --> R
    OK --> G[StorageService 读盘返回流<br/>Content-Type 取自 media_format.mime_type<br/>download 接口带 Content-Disposition]
```

要点：#29 / #43 为白名单接口（OPTIONAL_AUTH），有会话即识别、匿名为 null；每次实时查库不缓存（INV-05，保证下架后立即不可访问）。
