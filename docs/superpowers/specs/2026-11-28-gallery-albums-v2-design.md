# 图库二期：相册优先的图库与多选管理 — 设计文档

- 日期：2026-11-28
- 状态：待用户审阅
- 关联：`2026-11-28-gallery-photo-sets-design.md`（一期，已实现）、`docs/database/schema.sql`（v3 → v4）
- 拆分：本文只覆盖子项目 B。A（相机封面图 + “＋”满铺）已单独实现；C（主题系统 + 个人页）、D（贴装相机）各自另出设计。

## 1. 我对需求的理解（已与用户确认）

- 打开图库先看到**相册**，不是直接看到所有照片集。
- 默认只有“全部”和“最近”两个相册，其余由用户自建；一期的官方风格相册（贴纸 / 九宫格 / 动图…）去掉。
- 相册封面是一叠照片，向右上角错开；点进相册看到里面的照片集。
- 点进相册后可以**多选**：迁移到别的相册、分享、删除。
- 一个照片集最多属于一个自建相册；“迁移”就是从 A 搬到 B。
- 降低霓虹色，减少光污染；颜色走语义 token，方便 C 以后做主题。

## 2. 范围

**包含**：数据库 v4 与迁移；相册首页；相册内的照片集网格与多选操作栏；相册重命名 / 删除；图库与集合详情页的“降霓虹”；语义色 token（默认一套“纸色”）。

**不包含**：主题切换与个人页（C）；相册封面自定义 / 排序；风格相机（后续）；一次分享里混合不同格式的特殊处理（交给系统分享面板）。

## 3. 已确认的决定

| 主题 | 决定 |
|---|---|
| 官方风格相册 | 去掉；相机拍出的成片不再自动归类 |
| 默认相册 | “全部”（所有照片集）、“最近”（最近 7 天有活动的）；两者不入库，是虚拟相册 |
| 归属 | 一个照片集最多属于一个自建相册；未归类的只出现在“全部”（和“最近”） |
| 多选入口 | 在相册内长按照片集卡片进入多选 |
| 分享 | 每个选中的照片集分享它的封面（最新一张）；图片 / GIF / 视频混合时 MIME 用 `*/*` |
| 删除相册 | 只删相册，里面的照片集回到未归类，照片不动 |

## 4. 数据库 v4

`PRAGMA user_version = 4`，`Migrations.kt` 增加 `3L` 步骤，`CURRENT_VERSION = 4L`，`schema.sql` 与 `verify_migrations.py` 同步。

1. 删除官方相册成员关系和官方相册行：`DELETE FROM album_photo_set WHERE album_id IN (SELECT album_id FROM album WHERE album_origin = 0)`，`DELETE FROM album WHERE album_origin = 0`。
2. 一个照片集只保留一个自建相册：同一 `photo_set_id` 有多条成员关系时，保留 `added_at` 最大（相同则 `album_id` 最大）的一条。
3. 用唯一索引强制单归属：删除 `idx_album_photo_set_set`，建 `CREATE UNIQUE INDEX idx_album_photo_set_one ON album_photo_set (photo_set_id)`。
4. 删除 `camera_profile.style_key` 列（不再有用途）；`schema.sql` 删掉官方相册的种子数据。
5. `album` 表的 `album_key` / `album_origin` 列保留不动（避免重建表），之后只会出现 `album_origin = 1`。

`CreativeWorkDao.complete` 里“按 `style_key` 加入官方相册”的 SQL 删除；`CameraProfile` 及其 DAO / 映射里的 `style_key` 一并删除。

## 5. 领域模型与仓库

- `Album(id, name, setCount)`：只表示自建相册；删除 `isOfficial`、`key`、`OfficialAlbumKey`。
- `sealed interface AlbumRef { All; Recent; User(id: Long) }`，带 `fun routeArg(): String`（`"all"` / `"recent"` / 数字）与 `AlbumRef.parse(String)`，非法输入回到 `All`。
- `AlbumSummary(ref, name: String?, count, covers: List<MediaAsset>)`：首页卡片用，`covers` 最多 3 张，最新在前；`name` 对 `User` 是相册名，对 `All` / `Recent` 为 `null`（由界面按语言显示）。
- `PhotoSetRepository`：`observeSummaries(ref: AlbumRef)` 取代 `albumId: Long?`；`Recent` 的阈值是 `now - 7 天` 对 `photo_set.last_activity_at`；新增 `deleteSets(ids: Set<Long>)`（每个集合走现有 `deleteSet`，一次完成）。
- `AlbumRepository`：`observeAlbumSummaries(): Flow<List<AlbumSummary>>`（全部、最近、自建相册，顺序固定）、`moveSets(setIds: Set<Long>, albumId: Long?)`（单事务：先删这些集合的成员关系，再在 `albumId != null` 时插入；`null` 表示移出相册）、保留 `create` / `rename` / `delete`；删除 `addSet` / `removeSet`。
- 分享：新增 `PhotoSetRepository.coversForShare(ids: Set<Long>): List<MediaAsset>`，取每个集合的 `PhotoSetSummary.previews.first()`，跳过没有封面的集合；再用 `WorkRepository.shareIntent(assets)`，混合类型时 MIME 取 `*/*`（该函数需要支持）。

## 6. 界面

### 6.1 相册首页（`GalleryScreen`，路由 `gallery`）

- 顶栏：返回、标题“图库”、导入按钮。
- 两列网格：全部、最近、各自建相册、最后是“＋新建相册”卡片。
- 相册卡片：最多 3 张封面向右上角错开（沿用 `PhotoSetCard` 的错叠几何，轻微摇摆保留但幅度减半），下方名字 + 数量。没有封面时显示一个占位贴纸。
- 点卡片进入相册；长按自建相册弹出重命名 / 删除（复用 `AlbumNameDialog`）。

### 6.2 相册页（`AlbumScreen`，路由 `album/{ref}`）

- 顶栏：返回、相册名、（自建相册）溢出菜单：重命名、删除相册。
- 内容：该相册的照片集卡片网格（沿用 `PhotoSetCard`，两列）；空相册显示提示。
- 普通模式下，点卡片进入 `set/{id}`；**长按进入多选**。
- 多选模式：卡片左上角圆形勾选；顶栏显示“已选 N”和“全选”，返回键先退出多选；底部操作栏三项：
  - **迁移**：弹出相册列表（所有自建相册，当前所在相册置灰），另有“＋新建相册…”；选中项里只要有已归类的，再出现“移出相册”。完成后退出多选并提示。
  - **分享**：调用系统分享面板。
  - **删除**：二次确认，确认后整组连原图删除。
- 当相册内没有任何照片集时（例如全部被迁走），页面保持空状态，不自动返回。

### 6.3 删除一期遗留

`AlbumRow`、`SetActionsSheet`、官方相册的贴纸与文字、`Album.sticker()`（`cameraSticker` 仍用于卡片上的相机角标，保留）；`GalleryViewModel` 拆成 `GalleryViewModel`（首页）与 `AlbumViewModel`（相册页与多选）。

### 6.4 降霓虹与语义色

- 新增 `core:designsystem` 的 `LumaPalette`（`Stable` 数据类 + `LocalLumaPalette`），字段：`background`、`backgroundTint`（背景角上的柔光色，透明度不高于 0.12）、`card`、`accent`、`ink`、`mute`、`spot`（卡片投影色，透明度不高于 0.15）。默认实例 `PaperPalette`，低饱和。
- 图库首页、相册页、集合详情页只通过 `LocalLumaPalette` 取色；不再引用 `LumaColors.Pop*` 做大面积背景、渐变标题或高透明度投影。
- 集合详情页的夜色径向渐变改为更暗、更低饱和的 `night*` 三个字段，卡片投影 `spot` 同样降到 0.18 以下。
- 贴纸、角标、数量胶囊保留鲜艳色：它们是小面积的角色素材，不属于光污染。

## 7. 边界与风险

- 迁移：v3 里一个集合可能在多个自建相册里，步骤 2 只保留一个，必须在验证脚本里覆盖。
- 删除相册 / 迁移期间，相册页正在显示的集合列表要随数据库刷新，不能因为集合已不在当前相册而崩溃。
- 多选状态在屏幕旋转或进程重建后可以丢失（不持久化），但不能留下半选状态的操作栏。
- 多选删除要容错单个集合失败：其余继续删除，失败数量在提示里体现，不整体崩溃。
- 分享时某些集合没有封面（只有失败的作品）：跳过；全部都没有时提示“没有可分享的内容”。
- 导入（顶栏）继续进入“全部”，不自动归入当前相册。

## 8. 测试与验收

- JVM 单测：`AlbumRef.routeArg` / `parse`（含非法输入）；`Recent` 阈值函数（边界 7 天整）；封面选择（`covers` 最多 3、最新在前、无封面时为空）。
- `verify_migrations.py`：v3 样例库升级到 v4 后：官方相册与成员关系已删除；原先同时在两个自建相册里的集合只保留最新的那条；唯一索引存在且重复插入被拒绝；`camera_profile` 无 `style_key`。
- SQLite 模拟 DAO：`moveSets` 迁移 / 移出、`deleteUser` 后集合仍在“全部”、`observeSummaries(Recent)` 的阈值。
- 真机：首页卡片错叠方向与摇摆；新建相册 → 迁移 → 移出；多选三个操作；删除相册后集合回到全部；中英文；`AndroidRuntime:E` 为空。

## 9. 影响范围（文件级概览）

数据库与迁移：`docs/database/schema.sql`、`database-design.md`、`verify_migrations.py`、`Migrations.kt`、`AlbumDao`、`PhotoSetDao`、`CreativeWorkDao`、`CameraProfileDao` 及映射。领域：`core/model/.../album/*`、`PhotoSetSummary`、新 `AlbumRef`、`AlbumSummary`。仓库：`AlbumRepository`、`PhotoSetRepository`、`WorkRepository.shareIntent`。界面：`feature/gallery` 的首页、相册页、多选栏、迁移弹窗；`core/designsystem` 的 `LumaPalette`；`core/ui` 的相册文案；导航 `LumaNavHost`；字符串（中英文）。
