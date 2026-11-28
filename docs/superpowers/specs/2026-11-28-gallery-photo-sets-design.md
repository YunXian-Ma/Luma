# 图库改版：以原图为起点的照片集合 — 设计文档

- 日期：2026-11-28
- 状态：待用户审阅
- 关联：`docs/prd/v1.0.1.md`、`docs/database/schema.sql`（v2 → v3）、可视化样稿（`.superpowers/brainstorm/`，未纳入版本库）

## 1. 目标

图库从“原图 + 作品 + 工作台”的列表，改为**以原图为起点的照片集合**：

- 每张原图（底稿）开启一个集合；Luma 相机拍出的成片、之后的每次再创作都进入同一集合。
- 集合里的任何一张（原图或已创作的图）都能再用其他相机改造，结果回到同一集合并排到最前。
- 图库首页是两列“错叠卡片”，点开是可左右滑动的集合详情，底部就是相机轮盘。
- 视觉跟随 App 图标的“贴纸潮玩”风格，面向美洲青少年，文字尽量少。

## 2. 范围

**包含**

- 数据库 v3：`photo_set`、`album`、`album_photo_set`，以及 `media_asset` / `creative_work` / `camera_profile` 的新字段与迁移。
- 图库首页、集合详情页、相册（官方 + 用户自建）、长按菜单。
- 对已有图片再创作（抠图、九宫格、滤镜效果相机；视频项可做 GIF）。
- 相机页：拍完“神灯”吸入图库图标 + 图标弹跳，不再跳转；轮盘最后一格“＋”进入自定义相机。
- 九宫格：相机与再创作都先居中裁正方形再切 3×3；详情里以宫格展示，可点开单张。
- 贴纸风格素材：相册图标、新图角标等。

**移除**

- 图库“制作”区与三个工作台模块：`:feature:studio-splitter`、`:feature:studio-gif`、`:feature:studio-video`。
- 结果页 `:feature:reveal` 与原图详情页 `OriginalDetailScreen`（由集合详情取代）。

**不包含**

- 卡通 / 动漫 / Y2K / 赛博 / 胶片 / 像素等风格相机本身（后续子项目）；本次只预置对应官方相册，无内容时隐藏。
- 自定义相机创建页的改版（沿用现有 `CreateCameraScreen`，只换入口）。

## 3. 已确认的决定

| 主题 | 决定 |
|---|---|
| 数据方案 | 方案 A：新增 `photo_set` + `album` 表 |
| 分类 | 官方风格相册（自动归入）+ 用户自建相册（手动加入）都要 |
| 集合内删除 | 只删当前这一项；删原图也只删原图，其他保留；集合删空后消失 |
| 整组删除 | 首页长按卡片 → 删除整组（含原图），先确认 |
| 再创作入口 | 集合详情底部的相机轮盘，对当前这张生效 |
| 拍完后 | 神灯吸进图库图标 + 图标弹跳，留在相机页 |
| 首页卡片 | 阶梯错叠，向右上角错开（最新在左下最前） |
| 详情导航 | 页码点；把照片向上甩出 = 删除，带撤销 |
| 保存到相册 | 右上角分享按钮先弹小菜单：保存到相册 / 分享到… |
| 自定义相机入口 | 轮盘最后一格“＋” |
| 工作台 | 图库去掉“制作”区与三个工作台；GIF 相机保留 |
| 视觉 | 贴纸潮玩风，文字最少；新图提示 = 眨眼小相机，生成中 = 彩虹旋转圈 |

## 4. 数据模型（schema v3）

```sql
-- One photo set per original; survives deletion of that original.
CREATE TABLE photo_set (
  photo_set_id INTEGER PRIMARY KEY,
  root_media_asset_id INTEGER,          -- the original (底稿); NULL once the user deletes it
  cover_media_asset_id INTEGER,         -- primary image of the newest item, cached for the home grid
  last_activity_at INTEGER NOT NULL,    -- newest item time; home grid sort key
  created_at INTEGER NOT NULL
) STRICT;
CREATE INDEX idx_photo_set_activity ON photo_set (last_activity_at DESC, photo_set_id DESC);

-- New columns (also added to the CREATE TABLE statements in schema.sql):
--   media_asset.photo_set_id INTEGER            -- originals and generated outputs
--   creative_work.photo_set_id INTEGER          -- every work belongs to exactly one set
--   camera_profile.style_key TEXT               -- official album key the results go to; NULL = none
CREATE INDEX idx_creative_work_set_created ON creative_work (photo_set_id, created_at DESC, creative_work_id DESC);
CREATE INDEX idx_media_asset_set ON media_asset (photo_set_id);

CREATE TABLE album (
  album_id INTEGER PRIMARY KEY,
  album_key TEXT UNIQUE,                -- official albums only, e.g. 'stickers'
  album_origin INTEGER NOT NULL CHECK (album_origin IN (0, 1)),   -- 0=official, 1=user
  name TEXT,                            -- user albums only (1-18 chars); official names come from strings
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  CHECK ((album_origin = 0 AND album_key IS NOT NULL AND name IS NULL)
      OR (album_origin = 1 AND album_key IS NULL AND length(trim(name)) BETWEEN 1 AND 18))
) STRICT;

CREATE TABLE album_photo_set (
  album_id INTEGER NOT NULL,
  photo_set_id INTEGER NOT NULL,
  added_at INTEGER NOT NULL,
  PRIMARY KEY (album_id, photo_set_id)
) STRICT, WITHOUT ROWID;
CREATE INDEX idx_album_photo_set_set ON album_photo_set (photo_set_id);
```

**官方相册**（`album_origin = 0`；名称与图标来自字符串资源和贴纸素材，不存库）

| key | 中 / 英 | 自动归入来源（相机的 `style_key`） |
|---|---|---|
| — | 全部 / All | 虚拟相册，不入表 |
| `stickers` | 贴纸 / Stickers | 抠图相机 |
| `grids` | 九宫格 / Grids | 九宫格相机 |
| `loops` | 动图 / Loops | GIF 相机 |
| `toon` `anime` `y2k` `cyber` `film` `pixel` | 卡通 / 动漫 / Y2K / 赛博 / 胶片 / 像素 | 后续风格相机 |

规则：作品**生成完成**时，若其相机有 `style_key`，在同一事务里 `INSERT OR IGNORE` 进对应官方相册。没有任何集合的官方相册在首页不显示。

**迁移 v2 → v3**（`Migrations.kt` 新增一步，单事务）：

1. 建新表与新列，插入官方相册，给内置相机写 `style_key`。
2. 每个来源为相机 / 导入的原图建一个 `photo_set`，回填 `media_asset.photo_set_id`。
3. 每个作品归入其第一张输入图所在的集合（无输入的作品单独建集合）；其输出图回填同一集合。
4. 计算各集合的 `last_activity_at` 与封面；按 `style_key` 回填官方相册成员。

## 5. 行为规则

**集合的“项”**：原图（若还在）+ 集合内每个作品。

- 排序：处理中的在最前，其余按 `created_at` 倒序；原图自然在最后。
- 项的“主图”（用于封面与再创作素材）：原图 = 自身；单输出作品 = 输出；九宫格 = 其居中裁好的正方形输入（见下）。
- 未看提示：集合内存在 `status = 完成` 且 `viewed_at IS NULL` 的作品即显示新图角标；在详情里翻到该项时标记已看。

**再创作**：对当前项的主图生成一个新作品（同集合，输入 = 主图）。

| 相机 | 图片项 | 视频项（GIF 原片） |
|---|---|---|
| 原生 | 不显示 | 不显示 |
| 抠图 | ✓ | ✓（取首帧） |
| 九宫格 | ✓ | ✓（取首帧） |
| GIF | 不显示 | ✓ |
| 滤镜效果 / 自定义相机 | ✓ | 不显示 |
| ＋（新建相机） | 始终在最后一格 | 始终在最后一格 |

九宫格：先把源图**居中裁成正方形**存为一张中间图（`OriginKind.GENERATED`，作为该作品的第一输入），再切 3×3 输出。相机拍摄与再创作共用此流程。

**集合时间**：作品创建（处理中）与完成时都把集合 `last_activity_at` 更新为当前时间，并刷新封面。

**删除**

- 集合内删除一项：作品 → 删除作品与其输出文件；原图 → 删除原图文件与记录，`root_media_asset_id` 置空，引用它的作品保留（删除它们对原图的输入关联）。集合无项后连同相册成员关系一起删除。
- 撤销：详情页先隐藏该项并显示 5 秒撤销条，超时或离开页面时才真正删除。
- 首页整组删除：删除集合内所有作品、原图、输出文件与相册成员关系。
- 取消 `ASSET_IN_USE` 限制。

**拍照 / 导入**：每次拍照或导入都新建集合（原图 + 相机成片 / 后台作品）。

## 6. 界面与交互

视觉参考：样稿 `gallery-fun-v2.html`（首页 + 详情）、`genie.html`（神灯）。

**图库首页**（浅色，顶部霓虹渐变光晕）

- 顶栏：返回、渐变字标题、导入 ＋。
- 相册行：贴纸图标 + 单词标签（All / 有内容的官方相册 / 用户相册 / ＋）。长按用户相册：改名、删除（不删照片）。
- 两列集合卡片：阶梯错叠向右上；粗白边、轻微晃动；糖果色张数胶囊；新图 = 眨眼小相机角标；生成中 = 彩虹旋转圈；底部一个短时间词（now / 2h / Mon）。
- 长按卡片：加入相册、从当前相册移除、删除整组（确认）。
- 空状态：吉祥物 + 一句话。

**集合详情**（深紫夜色 + 霓虹光晕）

- 顶栏：返回；右上分享 → 小菜单（保存到相册 / 分享到…）。不显示文字标题，当前项的来源用一枚小贴纸标在照片左下角。
- 中间横向翻页，两侧露出前后项；页码点（渐变胶囊表示当前）。
- 上甩删除 + 撤销条；首次进入时一个上箭头提示。
- 九宫格项显示 3×3 宫格，点开进入单张横滑查看；抠图衬棋盘格；GIF 自动播放；视频项显示封面，点按播放。
- 底部相机轮盘（按第 5 节筛选），快门 = 再创作；生成中的新项以闪烁占位卡出现在第一页。

**相机页**

- 拍完：用快门瞬间的预览画面做神灯动画（约 620ms）吸进图库图标，图标放大回弹并出现新图角标；后台作品完成前角标为旋转圈。
- 轮盘最后一格“＋”：点快门进入自定义相机创建页。

## 7. 视觉素材

- 由生图模型按 App 图标风格生成（3D 光泽、白色贴纸描边、霓虹 `#5814F7 → #F51CAF → #FC5C55 → #FB820F → #FCB905`）。
- 首批：10 个官方相册图标、新建相册“＋”、新图角标（眨眼吉祥物）。透明底 WebP，放 `core/designsystem/src/main/res/drawable-nodpi/`，命名 `sticker_album_<key>.webp`、`sticker_badge_new.webp`。
- 这些是占位素材，用户可直接替换同名文件。

## 8. 模块与代码结构

- `core:ui`：迁入 `ArcCameraSelector`、`CameraCover`（相机页与集合详情共用；feature 之间不能互相依赖）。
- `core:designsystem`：`GenieEffect`（`drawBitmapMesh` 逐行变形 + 目标弹跳）、贴纸素材与 `Sticker` 组件。
- `core:database`：`PhotoSetDao`、`AlbumDao`，`CreativeWorkDao` / `MediaAssetDao` 增加集合维度查询，`Migrations` v3。
- `core:data`：`PhotoSetRepository`（集合列表、项、删除、整组删除）、`AlbumRepository`；`WorkRepository` 新增 `recreate(item, camera)`；`WorkProcessor` 增加正方形裁切、再创作输入处理、完成时归入官方相册。
- `core:model`：`PhotoSet`、`PhotoSetItem`、`Album` 等模型，每个一个文件。
- `feature:gallery`：重写为首页、集合详情、相册管理；保留 `CreateCameraScreen`。
- `feature:camera`：神灯、轮盘“＋”、不再导航到结果页。
- 删除 `:feature:reveal`、三个工作台模块及其导航路由。

## 9. 错误处理

- 再创作失败：该项保持失败状态，显示本地化原因（沿用 `LumaError` 代码）与重试。
- 迁移在单事务内执行，失败回滚，旧库不受影响。
- 删除操作有 5 秒撤销窗口；文件删除失败不影响记录删除（孤儿文件在启动时清理）。
- 神灯动画所需的预览截图拿不到时，降级为缩放淡出动画。

## 10. 测试

- 迁移：用 SQLite 执行 v2 `schema.sql` + 造数据 + 迁移语句，校验集合、归属、官方相册成员；执行 v3 `schema.sql` 校验新建库。
- 单元测试（纯函数）：集合内项排序与主图选择、再创作可用相机筛选、正方形居中裁切区域、神灯网格坐标、相对时间词。
- 真机：拍照 → 神灯 → 首页卡片 → 详情翻页 → 再创作（抠图 / 九宫格）→ 上甩删除 → 撤销 → 删原图后集合仍在 → 整组删除 → 相册新建 / 加入 / 移除 → 中英文各看一遍。
