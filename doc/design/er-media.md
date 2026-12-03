# E-R 图：E 负责的媒体三张表（供 #2 汇总）

> 所有者：E（media/）。表结构以 `src/main/resources/db/migration/V7__media.sql` 为准。
> 本文件只含 E 负责的 `media_format` / `media_file` / `media_purge_job` 三张表，供 #2 全库 E-R 图汇总时拼入；
> `article` 节点仅示意外键目标（其字段由 C 维护，不在此展开）。

```mermaid
erDiagram
    media_format {
        VARCHAR code PK "服务端按魔数判定的真实格式"
        VARCHAR media_kind "IMAGE / AUDIO"
        VARCHAR mime_type UK "响应 Content-Type"
        VARCHAR extension UK "存储文件扩展名规范形式"
    }
    media_file {
        BIGINT id PK
        BIGINT article_id FK "唯一归属文章，不可改派 BR-MEDIA-008"
        VARCHAR media_usage "COVER / INLINE_IMAGE / AUDIO"
        VARCHAR format_code FK "真实格式 → mime、扩展名"
        CHAR storage_key UK "系统生成 UUID，落盘路径不存库"
        VARCHAR original_name "下载 Content-Disposition 用 FR-MEDIA-005"
        INT size_bytes "图片≤5MB / 音频≤20MB"
        DATETIME linked_at "首次保存进文章引用；NULL=未关联"
        DATETIME created_at "上传时间，24h 清理起点 BR-MEDIA-004"
    }
    media_purge_job {
        BIGINT id PK
        VARCHAR storage_path UK "待删文件相对路径"
        SMALLINT attempts "已失败次数"
        VARCHAR last_error "最近一次失败原因"
        DATETIME first_failed_at
        DATETIME next_attempt_at "下次重试时间"
    }
    article {
        BIGINT id PK "C 的表，仅示意外键目标"
    }
    media_file }o--|| media_format : "format_code → code"
    media_file }o--|| article : "article_id → id"
```

说明：
- `media_purge_job` 无外键：其 `storage_path` 来自已删除 `media_file` 的落盘路径，源行删除后才入队，由 `MediaCleanupTask` 重试（BR-MEDIA-004、BR-DEL-004）。
- `media_file` 解除文章引用即删行（BR-DEL-006），故「已失去全部引用」在查询时命中不到任何行。
- 用途与格式大类是否匹配（封面不能是 MP3）由上传 Service 校验（MEDIA-01），库里不做复合外键。
