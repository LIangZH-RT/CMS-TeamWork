# 流程图 4：媒体上传（校验、落盘、关联）与下载判权

> 所有者：E（media/），审核 C。对应 `doc/design/README.md` #6。
> 代码核对：`MediaService.upload`（上传）、`MediaAccessPolicy.loadAndCheckReadable`（下载判权，#29/#43 共用）。
> 拒绝不泄露存在性：归属闸 / 权限闸失败一律 404，响应体与「资源不存在」逐字节一致（INV-09）。

## 4.1 上传：POST /api/articles/{id}/media（#28）

判序（安全语义，api-spec §3、INV-09）：**权限闸 404 → 归属闸 404 → 参数闸 400 → 状态闸 409 → 格式 / 大小 400**。
参数校验必须晚于归属闸：若先解析 `usage`，「非法 usage 得 400、合法 usage 得 404」的差异本身就成了探测文章是否存在的侧信道。

```mermaid
flowchart TD
    A[POST /api/articles/{id}/media<br/>multipart: usage + file] --> B{已登录?<br/>AuthInterceptor}
    B -- 否 --> R1[401 未登录]
    B -- 是 --> C{权限闸<br/>media:upload<br/>@RequiresPermission}
    C -- 否 --> R2[404 资源不存在]
    C -- 是 --> D[查文章归属与状态]
    D --> E{文章存在 未删除<br/>且作者是本人?}
    E -- 否 --> R2
    E -- 是 --> P{参数闸<br/>usage 合法且 file 非空?}
    P -- 否 --> R4[400 参数非法]
    P -- 是 --> F{状态 ∈ DRAFT/REJECTED/UNPUBLISHED?}
    F -- 否 --> R3[409 状态冲突]
    F -- 是 --> G[魔数判定真实格式<br/>MediaMagicDetector<br/>只读头部 16 字节]
    G --> H{格式在 media_format 白名单?}
    H -- 否 --> R4
    H -- 是 --> I{用途与格式大类匹配?<br/>图片↔IMAGE 音频↔AUDIO}
    I -- 否 --> R4
    I -- 是 --> J{大小 ≤ 上限?<br/>图片 5MB / 音频 20MB}
    J -- 否 --> R5[400 文件过大]
    J -- 是 --> K{声明的 Content-Type / 扩展名<br/>与真实格式一致?}
    K -- 否 --> R4
    K -- 是 --> L[生成 storage_key = UUID]
    L --> M[StorageService 流式落盘<br/>{cover|inline|audio}/{key}.{ext}]
    M --> N[写 media_file 行<br/>linked_at = NULL]
    N --> O[201 返回 media 信息<br/>含 url / download_url / linked=false]
```

要点：严格「先校验 → 再落盘 → 后写行」；任一校验失败都不落盘、不建资源记录。
封面 / 音频须用途与格式大类匹配（MEDIA-01）；音频容器只认 `M4A`/`M4B`/`M4P` 音频专用 brand，通用 MP4 容器（`mp42`/`isom`/`avc1`）一律 400（防 mp4 改名 `.m4a` 上传）。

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
    E -- 否 --> F{当前用户是作者本人<br/>或是管理员?}
    F -- 是 --> OK
    F -- 否 --> R
    OK --> G[StorageService 读盘返回流<br/>Content-Type 取自 media_format.mime_type<br/>download 接口带 Content-Disposition]
```

要点：#29 / #43 为白名单接口（OPTIONAL_AUTH），有会话即识别、匿名为 null；每次实时查库不缓存（INV-05，保证下架后立即不可访问）。
