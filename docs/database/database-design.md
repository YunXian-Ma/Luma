# Luma 本地影像创作数据库设计 - SQLite

## Assumptions

- 设计依据为 `docs/prd/v1.0.1.md` 与 `docs/prototype/v1.0.0.html`。PRD 明确当前是本地应用，不含账号、社区、云同步或自有后端。
- 相机目录由 18 台内置相机构成：4 台代码内置模式、11 台 AI 相机（含一台无参考图的提示词包相机）和 3 台本地贴图相机。相机的输入方式、参考图、提示词、分格切片和 GIF 编码由 `config_json.workflow` 描述；资源包相机初始锁定且未应用，用户可解锁、应用/隐藏和排序。
- AI 相机使用 `camera_kind = 2` 和 `workflow.mode = AI_CREATIVE`。用户图像处理、人像抠图、参考图合成、提示词、分格布局、切片和 GIF 编码都是独立的可选工作流配置；资源包可仅包含提示词，也可包含参考图和提示词。贴图相机也使用 `camera_kind = 2`，由 `workflow.mode = LOCAL_STICKER` 区分，各自 ZIP 只提供背景图并按原图尺寸 `COVER` 合成。
- 脚本版本记录在 `PRAGMA user_version`（当前为 14）；已安装的旧库由 `core/database/.../migration/Migrations.kt` 逐版本升级。v6 → v7 清理未发布的用户自建相机及素材，v7 → v8 增加 AI 参考素材类型和记录并把提示词迁入资源包，v8 → v9 将 AI 相机名称与说明对齐参考图主题，v9 → v10 让资源包相机完全数据驱动（`labels_json` 多语言标签、`preview_ref` 封面），按模板重命名 AI 相机键并新增五台 AI 模板相机；v10 → v11 下架暗黑幻想相机并新增三台分格动图相机；v11 → v12 为四个代码内置模式补上封面；v12 → v13 删除未使用的 `base_camera_profile_id` 列并保留相机目录数据；v13 → v14 新增无需参考图的 20 格梗图循环相机。
- 时刻以照片集为单位展示该组时间最新的静态图片，不区分拍摄、导入或生成来源；点入后按该图片的 `media_asset_id` 定位到对应照片或作品。
- 原始文件和成品存放在应用私有文件目录；数据库只存相对路径与媒体元数据。导入系统照片/视频时先复制到应用管理的存储，避免保存临时授权 URI。
- 用一条 `creative_work` 表示可再次编辑的创作记录；`creative_work_asset` 以输入/输出角色和顺序连接源素材与成品，支持一对多、多对多和组合创作。
- 创作参数和相机效果配置为按类型变化的 JSON 文本，仅用于还原编辑状态，不参与筛选、排序或连接。JSON 内容由应用校验。
- 导出到系统相册和分享属于一次性操作，不持久化导出历史；批量切块/抽帧作为一个作品组导出。若未来需要中断恢复或导出审计，再增加导出任务表。
- 时间戳统一为 UTC Unix epoch 毫秒。脚本要求 SQLite 3.37+（`STRICT` 表），并启用 WAL。
- 本脚本不声明外键约束，逻辑关系由应用服务维护；删除策略见下文。
- `camera_asset` 保存三条贴图背景（ID `1001`–`1003`）和十张 AI 模板图（ID `1004`、`1006`–`1014`），每次只安装当前相机对应 ZIP 中的资源。AI 提示词随 AI 相机包作为 `prompt.md` 安装到应用私有目录；贴图包只提供背景，不携带提示词。`draft_key` 与相关索引保留在表结构中用于迁移/遗留数据清理，不再用于新目录。
- 图库以“照片集合”组织一组相关图片与作品；时刻为每组展示最新静态图片，不以拍摄/导入/生成来源区分照片。照片集仍保留来源关联用于再次创作；删除一个图片只移除该图片或对应作品，不连带删除同组其他图片。相册中的“全部”“最近”是虚拟相册，其余是用户自建相册，一个照片集合最多属于一个自建相册。改动需运行 `python3 docs/database/verify_migrations.py`。

## ERD

```mermaid
erDiagram
  camera_profile o|--o{ creative_work : "用于创作"
  camera_profile o|--o{ camera_asset : "挂载生成素材"
  creative_work ||--o{ creative_work_asset : "包含输入或输出"
  media_asset ||--o{ creative_work_asset : "被创作引用"
  photo_set ||--o{ media_asset : "包含文件"
  photo_set ||--o{ creative_work : "包含作品"
  album ||--o{ album_photo_set : "收录"
  photo_set ||--o{ album_photo_set : "被收录"
```

## Relationship overview

- `camera_profile` 1:N `creative_work`：作品可选关联使用的预置相机配置；应用中不提供相机删除。v6 → v7 迁移把旧自建相机的作品引用置空，但保留作品中的名称与配置快照。
- `creative_work` 1:N `creative_work_asset`：删除作品时由服务删除关联记录；作品的结果文件仅在没有其他引用时清理，输入原素材默认保留。
- `media_asset` 1:N `creative_work_asset`：一个素材可被多个创作重复使用；删除素材前由服务检查关联。仍被作品引用时拒绝直接删除，要求用户先明确删除相关作品或解除引用。
- `photo_set` 1:N `media_asset` / `creative_work`：原图与由它产生的作品、输出共享 `photo_set_id`；`root_media_asset_id` 指向原图，删除原图时置空，集合在没有任何项时由服务删除。
- `album` 1:N `photo_set`（经 `album_photo_set`，一个集合最多属于一个相册）：用户手动迁移；删除集合时由服务删除其收录行，删除相册只删收录行。
- `camera_profile` 1:N `camera_asset`：三条贴图相机与三台 AI 相机分别引用资源包背景或参考图。`creative_work.camera_config_snapshot_json` 可通过 workflow 节点的 `assetId` 或 `referenceImageAssetId` 逻辑引用素材；这不是外键，`deleteUnused` 清理前会用 `json_tree` 检查处理中/失败作品的配置快照。
- 上述关系均为逻辑引用，schema 中没有 `FOREIGN KEY` / `REFERENCES`；写入、删除和孤儿文件清理必须由应用保证一致性。

## Tables

### `media_asset`（媒体素材）

- **Purpose:** 保存应用管理的原始素材、导入素材和生成文件的元数据；图片/视频字节本身不进入 SQLite。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `media_asset_id` | `INTEGER` | 素材本地标识 | 主键，SQLite rowid 别名 |
  | `media_kind` | `INTEGER` | 媒体类型：1=图片；2=视频；3=GIF | 必填，`CHECK` 限定取值 |
  | `origin_kind` | `INTEGER` | 来源：0=相机；1=系统选择器；2=应用生成 | 默认 0，`CHECK` 限定取值 |
  | `storage_path` | `TEXT` | 应用私有目录内的相对路径 | 必填、唯一 |
  | `thumbnail_path` | `TEXT` | 缓存缩略图路径 | 可空 |
  | `mime_type` | `TEXT` | 文件 MIME 类型 | 必填 |
  | `width_px` / `height_px` | `INTEGER` | 像素宽高 | 可空；有值时必须大于 0 |
  | `duration_ms` | `INTEGER` | 视频或动图时长，毫秒 | 可空；有值时不得小于 0 |
  | `file_size_bytes` | `INTEGER` | 文件大小，字节 | 可空；有值时不得小于 0 |
  | `captured_at` | `INTEGER` | 原始拍摄时间，UTC epoch 毫秒 | 可空 |
  | `created_at` / `updated_at` | `INTEGER` | 入库时间 / 最后更新时间，UTC epoch 毫秒 | 必填；`updated_at` 由触发器维护 |
  | `photo_set_id` | `INTEGER` | 所属照片集合（原图或生成输出） | 可空，逻辑引用 `photo_set` |

- **Keys:** 主键 `media_asset_id`；唯一键 `storage_path`。
- **Relationships:** 通过 `creative_work_asset` 与创作记录关联；数据库不声明外键。
- **Indexes:**
  - `idx_media_asset_created`：图库最近素材按 `created_at DESC` 排序。
  - `idx_media_asset_kind_created`：按图片/视频/GIF 筛选并按创建时间排序。
  - `idx_media_asset_set`：查找某照片集合的文件（清理与删除集合）。
- **Notes:** 原始媒体与生成结果都作为独立文件记录；用户删除来源素材时，服务先检查是否仍被创作引用。

### `camera_profile`（相机配置）

- **Purpose:** 保存共享相机目录中的十八台内置拍摄预置及其解锁、应用状态、顺序、多语言标签和封面。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `camera_profile_id` | `INTEGER` | 相机配置本地标识 | 主键，SQLite rowid 别名 |
  | `profile_key` | `TEXT` | 稳定配置键，如 `native`、`ai-summer-cartoon` | 必填、唯一 |
  | `profile_origin` | `INTEGER` | 配置来源：0=内置；1=遗留用户创建值（v7 清理） | 默认 0，`CHECK` 限定取值 |
  | `camera_kind` | `INTEGER` | 0=普通拍照；1=遗留参数效果；2=AI/创意相机；3=GIF；4=图片切块；5=视频 | 必填，`CHECK` 限定取值；`config_json.workflow.mode` 区分 `AI_CREATIVE` 与 `LOCAL_STICKER` |
  | `name` | `TEXT` | 相机默认展示名称；目录名称由 UI 本地化 | 必填，1–18 字符 |
  | `description` | `TEXT` | 成片效果说明 | 可空 |
  | `prompt` | `TEXT` | 遗留 AI 提示词字段 | 可空；当前 AI 提示词由资源包提供 |
  | `config_json` | `TEXT` | 滤镜、布局或模型配置；AI 工作流的输入模式、参考图合成、提示词、切片及 GIF 编码均可独立省略或配置 | 默认 `{}`，由应用校验 |
  | `preview_ref` | `TEXT` | 预览封面资源键或应用私有路径 | 可空 |
  | `sort_order` | `INTEGER` | 共享相机目录的显示顺序 | 默认 0，不得小于 0 |
  | `is_enabled` | `INTEGER` | 是否应用到相机轮盘：0=隐藏；1=显示 | 默认 1，`CHECK` 限定取值；锁定的相机不能应用 |
  | `created_at` / `updated_at` | `INTEGER` | 创建 / 最后更新时间，UTC epoch 毫秒 | 必填；`updated_at` 由触发器维护 |
  | `is_unlocked` | `INTEGER` | 是否已解锁：0=锁定；1=已解锁 | 默认 1，`CHECK` 限定取值；v5 新增 |

- **Keys:** 主键 `camera_profile_id`；唯一键 `profile_key`。
- **Relationships:**
  - 可选关联多条 `creative_work`；脚本无外键，历史作品可保留配置快照。
- **Indexes:**
  - `idx_camera_profile_display`：读取已应用的相机并按显示顺序排列。
  - `profile_key` 唯一键服务按稳定 key 查找配置。
- **Notes:** 新库和升级库都包含相同的十八台预置相机。四个代码内置模式保持已解锁且已应用；资源包相机初始锁定且未应用。相机轮盘只显示 `is_enabled = 1 AND is_unlocked = 1` 的相机，管理页列出全部预置相机；排序由服务按新顺序将 `sort_order` 重写为 10、20、30……应用不提供用户相机创建或删除 API。添加 AI 相机只需提供相机目录记录与相应资源包，不必为每台相机新增 Kotlin 分支；prompt-only 资源包不需要 `camera_asset` 行。

  AI 工作流配置位于 `config_json.workflow`，下列字段独立可选：`aiInputMode` 选择 `FACE_CROP`、`PERSON_CUTOUT` 或 `FULL_PHOTO`；`referenceImageAssetId` 指定可选参考图，`includeReferenceImage` 可选择是否把它作为第二张 AI 输入（省略时按参考图是否存在推断）；`generationPrompt` 与 `promptPackKey` 提供可选场景提示；`sprite` 指定可选分格布局；`splitSpriteSheet` 与 `encodeGif` 独立控制切片与 GIF 编码（省略时，有 `sprite` 则两者默认开启）。切片但不编码 GIF 会输出每格独立图片；开启 GIF 但不切片会把整张结果编码为单帧 GIF。

### `creative_work`（创作记录）

- **Purpose:** 保存一次可预览、重试或重新编辑的创作流程及其参数、状态和相机快照。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `creative_work_id` | `INTEGER` | 创作记录本地标识 | 主键，SQLite rowid 别名 |
  | `work_kind` | `INTEGER` | 类型：0=相机照片；1=AI 静态；2=AI 动态；3=GIF；4=切块；5=视频；6=视频抽帧；7=连续动作 | 必填，`CHECK` 限定取值 |
  | `status` | `INTEGER` | 状态：0=草稿；1=处理中；2=完成；3=失败 | 默认 0，`CHECK` 限定取值 |
  | `camera_profile_id` | `INTEGER` | 使用的相机配置 | 可空；图库素材发起的创作可不关联 |
  | `camera_name_snapshot` | `TEXT` | 创建时的相机名称快照 | 可空 |
  | `camera_config_snapshot_json` | `TEXT` | 创建时的相机效果配置快照 | 默认 `{}` |
  | `parameters_json` | `TEXT` | 当前类型的创作参数，如 GIF 区间/速度、切块布局 | 默认 `{}` |
  | `error_message` | `TEXT` | 最近一次失败原因：存语言无关的错误代码（如 `NO_PERSON`），界面按当前语言翻译；旧数据可能是中文原文 | 可空 |
  | `attempt_count` | `INTEGER` | 已执行的生成次数 | 默认 0，不得小于 0 |
  | `created_at` / `updated_at` | `INTEGER` | 创建 / 最后更新时间，UTC epoch 毫秒 | 必填；`updated_at` 由触发器维护 |
  | `completed_at` | `INTEGER` | 最近完成时间，UTC epoch 毫秒 | 可空 |
  | `viewed_at` | `INTEGER` | 首次打开成品时间，UTC epoch 毫秒 | 可空；空值用于未读标记 |
  | `photo_set_id` | `INTEGER` | 作品所属照片集合 | 可空，逻辑引用 `photo_set` |

- **Keys:** 主键 `creative_work_id`；无额外自然唯一键。
- **Relationships:** 可选关联一条 `camera_profile`；通过 `creative_work_asset` 关联多个输入素材和输出结果。
- **Indexes:**
  - `idx_creative_work_created`：作品库按创建时间倒序读取。
  - `idx_creative_work_kind_created`：按作品类型筛选并倒序读取。
  - `idx_creative_work_processing_failed_updated`：处理中和失败记录的队列；查询使用 `status IN (1, 3)` 并按状态、更新时间排序。
  - `idx_creative_work_unseen_done`：部分索引，服务已完成且 `viewed_at IS NULL` 的未读作品提示。
  - `idx_creative_work_camera_profile`：按相机配置关联/清理作品。
  - `idx_creative_work_set_created`：按集合读取作品，新的在前。
- **Notes:** 失败记录保留原始输入，可增加 `attempt_count` 并更新错误信息后重试；不会覆盖来源素材。v2 → v3 迁移会删除旧版原生相机记录的作品（其输出就是原图本身，`origin_kind` 为 0/1），v3 中原图本身即是集合的第一项。

### `creative_work_asset`（创作素材关联）

- **Purpose:** 连接创作与输入/输出媒体，并记录组合素材或切块/抽帧结果的顺序。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `creative_work_asset_id` | `INTEGER` | 关联记录本地标识 | 主键，SQLite rowid 别名 |
  | `creative_work_id` | `INTEGER` | 所属创作记录 | 必填，逻辑引用 |
  | `media_asset_id` | `INTEGER` | 输入或输出媒体 | 必填，逻辑引用 |
  | `asset_role` | `INTEGER` | 关系角色：1=输入/来源；2=输出/结果 | 必填，`CHECK` 限定取值 |
  | `position` | `INTEGER` | 在输入或输出序列中的顺序，从 0 开始 | 默认 0，不得小于 0 |

- **Keys:** 主键 `creative_work_asset_id`；唯一键 `(creative_work_id, asset_role, position)`，确保同一创作的输入/输出顺序唯一。
- **Relationships:** 分别逻辑关联一条 `creative_work` 和一条 `media_asset`；脚本无外键，服务负责清理关联。
- **Indexes:**
  - 唯一键前缀支持按创作、角色和顺序读取输入/输出。
  - `idx_creative_work_asset_media_role`：从原始素材反查相关创作、检查删除引用。
- **Notes:** 同一素材可被多个创作复用；GIF、切块、抽帧等输出可在同一创作下保存多条结果，并通过 `position` 稳定排序。

### `photo_set`（照片集合）

- **Purpose:** 组织同一拍摄/导入场景及其相关图片和作品。时刻显示集合中最新的静态图片；删除其中一个图片不会连带删除同组其他图片或作品。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `photo_set_id` | `INTEGER` | 照片集合本地标识 | 主键，SQLite rowid 别名 |
  | `root_media_asset_id` | `INTEGER` | 再次创作使用的来源图片 | 可空；删除来源图片后置空，不代表删除同组其他图片 |
  | `cover_media_asset_id` | `INTEGER` | 最新一项的主图，缓存给图库网格 | 可空 |
  | `last_activity_at` | `INTEGER` | 最新一项的时间；图库排序键 | 必填，默认当前时间 |
  | `created_at` | `INTEGER` | 集合创建时间，UTC epoch 毫秒 | 必填，默认当前时间 |

- **Keys:** 主键 `photo_set_id`。
- **Relationships:** 通过 `photo_set_id` 逻辑关联多条 `media_asset` 与 `creative_work`；通过 `album_photo_set` 被相册收录。
- **Indexes:** `idx_photo_set_activity`：图库网格按最近活动倒序。
- **Notes:** v2 → v3 迁移时每张相机/选择器图片开启一个集合；作品沿输入关系回溯到相关集合。`root_media_asset_id` 仅保留再创作的来源关联；时刻不根据它区分或筛除图片。

v3 → v4：删除官方风格相册（`album_origin = 0`）及其成员关系；同一照片集出现在多个自建相册时，只保留 `added_at` 最新的一条（相同则保留 `album_id` 较大者）；`idx_album_photo_set_set` 换成唯一索引 `idx_album_photo_set_one`，保证一个照片集最多属于一个相册；删除 `camera_profile.style_key`。图库里的“全部”和“最近”是虚拟相册，不入库。

v4 → v5：`camera_profile` 新增 `is_unlocked`（默认 1，现有相机全部保持已解锁）；`idx_camera_profile_display` 改为 `(is_enabled, sort_order, camera_profile_id)`，内置与用户相机不再按来源分组排序。

v5 → v6：新增 `camera_asset` 表（`asset_kind` 0/1/2 的 `CHECK`，`storage_path` 唯一）及索引 `idx_camera_asset_camera`、`idx_camera_asset_draft`；不改动既有表。

v6 → v7：将开发期用户自建相机目录替换为十台内置预置；清除 `profile_origin = 1` 相机及其素材，将历史作品中的相机引用置空，并保留作品快照、照片集合和媒体；为贴图预置写入三条打包背景素材记录。

v7 → v8：重建 `camera_asset` 以允许 `asset_kind = 3`（AI 参考图），保留既有贴图背景并新增三条 AI 示例图记录；AI 相机配置及既有 AI 作品快照改为引用参考素材 ID、移除内嵌提示词，作品状态与成品保持不变。

v8 → v9：更新三台内置 AI 相机的名称与说明，使其对应霓虹都市、暗黑幻想和方块世界参考图；不改动 profile key、资源包映射、解锁状态或作品记录。

v9 → v10：`camera_profile` 新增 `labels_json`（`{"zh":{"name","description"},"en":{…}}`），UI 名称与描述只读这一列；资源包相机的 `preview_ref` 指向 `file:///android_asset/camera-covers/<key>.jpg`。AI 相机键改为 `ai-neon-city`、`ai-dark-fantasy`、`ai-voxel-buddy`（ID 与解锁状态不变），新增 ID 12–16 的盒装手办、表情包、名画贵族、悬赏通缉、黏土小人相机及素材 1007–1011。新增相机只需资源包目录与这两张表的记录，无需改代码。

v10 → v11：删除 ID 7 的 `ai-dark-fantasy` 及素材 1005（历史作品只清空 `camera_profile_id`，保留快照）；新增 ID 17–19 的魔性摇摆、喷嚏火箭、泡泡糖爆炸相机及素材 1012–1014。它们使用 `"sprite":{"rows","columns","frameMs"}`；默认按分格切帧并编码为循环 GIF，新工作流也可通过 `splitSpriteSheet` 与 `encodeGif` 独立覆盖这两个默认值。

v11 → v12：`native`、`cutout`、`nine-grid`、`gif` 的 `preview_ref` 指向 `camera-covers/<key>.jpg`；这些封面放在 `feature/gallery/resource-packs/<key>/cover.jpg`，目录中只有封面，不生成 ZIP。

v12 → v13：重建 `camera_profile`，移除未使用的基础相机字段与索引；逐列复制原有相机数据，保留 profile ID、解锁状态、顺序、多语言标签和封面。

v13 → v14：新增 ID 20 的 prompt-only 梗图循环相机。该相机只在资源包 ZIP 中安装 `prompt.md`，以完整用户照片作为唯一图像输入，不抠图、不带参考图输入；`sprite`、`splitSpriteSheet` 与 `encodeGif` 将 20 格输出切分并编码为循环 GIF，无需 `camera_asset` 行。

### `album`（相册）

- **Purpose:** 用户自建相册。图库里的“全部”和“最近”是虚拟相册，不入库。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `album_id` | `INTEGER` | 相册本地标识 | 主键，SQLite rowid 别名 |
  | `album_key` | `TEXT` | v4 起不再使用（曾是官方相册 key） | 唯一；v4 起始终为空 |
  | `album_origin` | `INTEGER` | 相册来源：0=官方（v4 起不再使用）；1=用户创建 | 必填，`CHECK` 限定取值 |
  | `name` | `TEXT` | 用户相册名称 | 用户相册有值，1–18 字符 |
  | `sort_order` | `INTEGER` | 显示顺序 | 默认 0，不得小于 0 |
  | `created_at` | `INTEGER` | 相册创建时间，UTC epoch 毫秒 | 必填，默认当前时间 |

- **Keys:** 主键 `album_id`；唯一键 `album_key`；表级 `CHECK` 保留官方相册有 key 无名称、用户相册无 key 有名称的约束。
- **Relationships:** 通过 `album_photo_set` 收录多个 `photo_set`。
- **Notes:** v4 起不再预置官方风格相册；一个照片集合最多属于一个相册；删除相册只删除收录行，集合不受影响。

### `album_photo_set`（相册收录）

- **Purpose:** 记录照片集合所在的自建相册（一个集合最多一个）。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `album_id` | `INTEGER` | 相册 | 必填，逻辑引用 |
  | `photo_set_id` | `INTEGER` | 照片集合 | 必填，逻辑引用，唯一 |
  | `added_at` | `INTEGER` | 加入时间，UTC epoch 毫秒 | 必填 |

- **Keys:** 主键 `(album_id, photo_set_id)`，`WITHOUT ROWID`。
- **Indexes:** 主键前缀按相册读取集合；`idx_album_photo_set_one`（唯一）：保证一个集合只属于一个相册，也用于查找某集合所在相册。

### `camera_asset`（相机素材）

- **Purpose:** 保存资源包安装的贴图背景与 AI 参考图，并通过素材 ID 供本地合成或远端 AI 工作流读取。表结构仍保留旧版素材类型与草稿字段，便于遗留数据清理。
- **Columns:**

  | Column | Type | Meaning | Constraints |
  |---|---|---|---|
  | `camera_asset_id` | `INTEGER` | 素材本地标识 | 主键，SQLite rowid 别名 |
  | `camera_profile_id` | `INTEGER` | 素材所属的预置相机 | 六条 v8 资源均关联对应相机；可空值仅供孤儿/遗留行清理 |
  | `draft_key` | `TEXT` | 遗留草稿会话标识 | 可空；新目录素材不使用草稿 |
  | `asset_kind` | `INTEGER` | 素材类型：0=background；1=遗留 decoration；2=遗留 glow_texture；3=AI reference | 必填，`CHECK` 限定取值 |
  | `storage_path` | `TEXT` | 应用私有目录内的相对路径（`assets/` 目录） | 必填、唯一 |
  | `width` / `height` | `INTEGER` | 素材的像素宽高 | 必填 |
  | `description` | `TEXT` | 背景素材说明 | 必填 |
  | `adapter_key` | `TEXT` | 素材来源标识 | 必填；当前资源包素材为 `resource_pack` |
  | `created_at` | `INTEGER` | 素材创建时间，UTC epoch 毫秒 | 必填，默认当前时间 |

- **Keys:** 主键 `camera_asset_id`；唯一键 `storage_path`。
- **Relationships:** 可选关联一条 `camera_profile`；`creative_work.camera_config_snapshot_json` 可能以 `{"assetId": N}` 逻辑引用它，脚本无外键。
- **Indexes:**
  - `idx_camera_asset_camera`：按所属预置相机定位素材。
  - `idx_camera_asset_draft`：保留的遗留草稿索引。
- **Notes:** `1001`–`1003` 分别对应贴图背景，`1004`、`1006`–`1014` 对应 AI 模板图，存储路径见 `schema.sql`。安装器按 `cameraKey` 获取单个 ZIP，依 `asset_kind` 只接受贴图包的 `background.jpg` 或 AI 包的 `reference.png` 与 `prompt.md`，并校验图片尺寸后安装到应用私有目录；AI prompt 侧车文件按 asset ID 读取，放在嵌套 assets 目录以避开顶层孤儿文件扫描。`AssetManager.cleanUnused()` 仍使用 `deleteUnused` 清理游离素材：仅当 `camera_profile_id IS NULL`、（`draft_key IS NULL` 或 `created_at` 早于 24 小时）且没有 `status IN (1, 3)` 的 `creative_work` 经 `json_tree(camera_config_snapshot_json)` 以 `key = 'assetId' AND value = camera_asset_id` 引用时，才删除数据行和对应文件；处理中/失败作品引用的素材仍保留。

## Query-to-index map

| Query | Served by |
|---|---|
| 最近素材，全部类型 | `idx_media_asset_created` |
| 最近素材，按图片/视频/GIF 筛选 | `idx_media_asset_kind_created` |
| 最近作品，按时间倒序 | `idx_creative_work_created` |
| 按作品类型筛选并按时间倒序 | `idx_creative_work_kind_created` |
| 查找处理中/失败待重试记录（按状态分组、组内按更新时间倒序） | `idx_creative_work_processing_failed_updated` |
| 查找未读的已完成作品 | `idx_creative_work_unseen_done` |
| 列出已应用的相机并按顺序展示 | `idx_camera_profile_display` |
| 打开某创作的有序输入/输出媒体 | `UNIQUE (creative_work_id, asset_role, position)` |
| 从某原始素材查看关联作品 | `idx_creative_work_asset_media_role` |
| 按相机配置查找关联作品 | `idx_creative_work_camera_profile` |
| 图库网格：最近活动的照片集合 | `idx_photo_set_activity` |
| 某照片集合的作品，新的在前 | `idx_creative_work_set_created` |
| 某照片集合的文件 | `idx_media_asset_set` |
| 某相册的照片集合 | `album_photo_set` 主键 |
| 某照片集合所在相册 | `idx_album_photo_set_one` |

## Design decisions

- **主键:** 使用 SQLite `INTEGER PRIMARY KEY`，复用 rowid，适合纯本地移动端数据库；不需要跨设备身份或分布式 ID。
- **媒体存储:** 图片、视频和 GIF 以文件形式存于应用私有目录；数据库存相对路径、MIME、尺寸、时长和文件大小，避免大 BLOB 膨胀数据库及备份。
- **创作关系:** 输入和成品都作为 `media_asset`；通过关联表区分来源/结果角色和顺序。相同来源可被多次编辑，切块/抽帧可批量保存。
- **可复现性:** 保存创作类型、参数 JSON、相机名称与效果快照；动态 JSON 不参与查询。可筛选字段如类型、状态、创建时间均单独建列。
- **时间:** 统一 UTC epoch 毫秒；`updated_at` 触发器在更新时递增，避免同一毫秒内写入导致时间戳不变。
- **外键与删除:** 按 skill 默认不在 DDL 中声明外键。删除创作时服务删除其关联行；仅当结果文件不再被其他记录引用时清理文件。输入原素材默认保留。删除素材前检查关联并要求明确处理范围，避免原图或派生作品意外丢失。
- **软删除:** 当前不添加软删除列；作品库删除走明确的服务层删除流程，减少所有查询都要过滤删除状态的负担。
- **非持久化数据:** 相机预览过程中的临时 UI 状态和单次导出操作不进入作品 schema；只有用户保存的创作和媒体进入数据库。

## Schema script

- File: `docs/database/schema.sql`
- Fresh database script, schema version `7`.
- Frozen v2 script for migration checks: `docs/database/fixtures/schema_v2.sql`.

## Verification

- `python3 docs/database/verify_migrations.py`：用 `schema.sql` 建新库，再用 v2 快照建旧库并执行 `Migrations.kt` 中的迁移，检查照片集合回填、相册规则、相机解锁与排序、资源类型约束和 `deleteUnused` 清理，以及 v6 → v7、v7 → v8 资源迁移和 v8 → v9 AI 名称更新；最后比对新库与升级库的表结构及十台预置目录。
- 使用 `sqlite3 3.53.4` 在内存数据库执行完整 `schema.sql`，建表、触发器与内置相机配置写入成功。
- 插入代表性素材/创作/关联记录并更新创作状态；`updated_at` 触发器生效，`PRAGMA integrity_check` 返回 `ok`。
- `EXPLAIN QUERY PLAN` 确认作品类型列表、未读作品列表、处理中/失败队列、素材反查分别使用 `idx_creative_work_kind_created`、`idx_creative_work_unseen_done`、`idx_creative_work_processing_failed_updated` 和 `idx_creative_work_asset_media_role`。
- 脚本包含 `PRAGMA journal_mode = WAL`；内存数据库本身不能验证文件型 WAL，需在 Android 实际数据库文件上确认运行模式。

## Later, if needed

- 需要恢复未完成导出或查看导出历史时，再增加导出任务与奖励验证记录；当前 PRD 不要求保留这些记录。
- 若需要跨设备同步，再增加账号/远端同步标识和冲突处理；不属于当前本地版本。
