# Luma Android 原生开发实现指南（面向 Claude Sonnet 5.5）

- **文档编写者**：Gemini Hydrogen
- **执行目标模型**：Claude Sonnet 5.5
- **参考基线**：
  - PRD：`/Users/kika/code/android_project/project/Luma/docs/prd/v1.0.1.md`
  - 交互原型：`/Users/kika/code/android_project/project/Luma/docs/prototype/v1.0.0.html`（已确认方向 2：`/Users/kika/code/android_project/project/Luma/docs/prototype/direction-approved.md`）
  - 数据库设计：`/Users/kika/code/android_project/project/Luma/docs/database/database-design.md`、`/Users/kika/code/android_project/project/Luma/docs/database/schema.sql`
- **目标**：指导完成 Luma Android 原生端从 0 到 1 的工程搭建、色彩样式系统落地、核心页面与交互动效实现，以及本地媒体/创作闭环交付。

---

## 1. 编写者说明与开发约束

我是 **Gemini Hydrogen**。本指南为 **Claude Sonnet 5.5** 梳理了可直接落地的 Android 原生工程计划，重点解决“视觉样式还原度”、“PRD 与原型差异收敛”、“本地数据与媒体架构一致”三件事。

开发过程中必须遵守以下产品与工程红线：
1. **本地优先，无账号/无社区/无后端**：当前版本不引入登录、社区信息流、云同步。所有原始拍摄素材、导入素材、生成成品均存储在应用私有目录（`filesDir` / `cacheDir` 规范划分），元数据使用 SQLite（对应 `schema.sql`）。
2. **原始素材不可破坏**：任何滤波、切块、GIF 合成、抽帧或未来 AI 创作，均不得覆盖原图/原视频；必须通过 `creative_work` 与 `creative_work_asset` 建立逻辑关联。
3. **相机首页沉浸优先**：首屏必须是全屏实时取景相机，底部采用原型中的弧形效果相机选择器（当前选中相机即中心拍摄按钮，**不设独立快门键**，**不使用半圆形机械转盘或普通横向 Carousel**）。
4. **商业化边界**：当前版本**不接入任何广告**（已移除激励广告模块），保存与分享直接执行；后续如需商业化，再按 PRD 只在用户主动导出时接入，且不得污染创作流。相机栏（`cameras`）的解锁流程目前只是倒计时占位，不含任何广告 SDK；它仅在存在 `is_unlocked = 0` 的相机时出现，接入真实激励广告前需重新评估本条。
5. **V1.0 与 V1.1 边界处理**：原型中出现了“证件相机、AI 美颜、AI 风格”以及自定义相机弹窗，但 PRD 将 AI 创意相机归入 V1.1。当前 V1.0 原生工程的内置相机只有**原生相机、抠图、朋友圈九宫格、GIF 动图**四台：
   - 抠图使用端上人像分割（ML Kit 自拍分割，离线、无需 Google Play 服务），拍摄后在后台生成透明背景 PNG。
   - 九宫格拍摄后在后台切成 3×3；GIF 相机点按录制约 2.5 秒无声短片并在后台转为循环 GIF；任意相机长按快门均可录制视频。
   - 参数型效果相机不再预置，滤镜引擎保留给用户自定义相机。图库以原图为起点组织为照片集合，可在集合内用相机轮盘再创作；切图 / GIF / 抽帧工作台已移除。
   - 其他 AI 创意相机（V1.1）同样使用 `camera_kind = 2`，以 `config_json.preset` 区分；功能上线前不预置，避免 V1.0 出现假功能。

---

## 当前版本设计：底栏、视觉风格与拍摄设置

- **导航与图库**：相机是独立冷启动页，不显示图库底栏；点相机图库入口后进入图库空间，默认「图库」。图库空间含「照片」「图库」「时刻」「我的」四个一级栏目，切换不经过相机路由；一级页系统返回或页面返回按钮回到相机。照片只查询仍存在的图片原图根素材，按 `captured_at ?: created_at` 和设备本地日期分组；点击照片在其照片集详情定位该原图，若原图已删除则显示不可用状态而不跳到其他项目。图库继续管理「全部 / 最近 / 自建相册」。
- **时刻**：只从本机原图即时生成年份、周末和连续拍摄图集，不从时间推断地点、人物或语义事件。年份和周末使用 `captured_at ?: created_at`；连续拍摄仅含相机原图，至少两张，相邻间隔不超过 2 小时、整组跨度不超过 12 小时，可跨午夜。事件卡片打开该事件的照片网格，再点照片进入对应照片集并定位原图；不复制媒体、不改相册分类、不增加数据库表。
- **我的与视觉风格**：本地个人页，不创建账号、不收集资料。提供语言、应用版本与隐私说明；语言沿用系统／简体中文／英语设置。应用只有一套低饱和配色（`StudioPalette`），不提供主题切换，不使用贴纸、摆动动画或高饱和渐变。相机轮盘封面由 `core:ui` 的 `CameraCover` 用 Canvas 绘制写实插画（镜头、纸雕剪影、九宫格印样、胶片条、金属雕刻加号），不打包位图；应用图标保持不变。
- **拍摄设置**：相机右上角齿轮替换「⋯」，设置仅存本机。首版提供原始取景、3:4、1:1、9:16 的构图比例，按持机方向对调长短边；预览对应照片取景。参考线默认开启，水平仪和倒计时默认关闭；倒计时提供 3 秒／10 秒、可取消，离开相机或换相机时取消，不改变双击翻转或长按录制。水平仪无有效传感器数据时不画虚假的水平线。
- **权限与声音边界**：本轮不新增权限、网络请求或声音播放。离线声控、笑脸抓拍及悬浮截图在后续各自验证后接入，首版不展示不可用的开关。真机断开期间验证构建、单测、隐私清单；触控、裁切和传感器留待真机核对。

---

## 2. 原型色彩与视觉样式提取规范（Design Tokens）

以下样式全部精确提取自 `/Users/kika/code/android_project/project/Luma/docs/prototype/v1.0.0.html`，Claude Sonnet 5.5 在编写 Jetpack Compose `Color.kt`、`Theme.kt`、`Type.kt`、`Shape.kt` 时应严格对齐。

### 2.1 双极视觉基调
Luma 采用“**暗房取景 + 浅色编辑图库**”的混合视觉语言：
- **相机取景 / 详情沉浸页 / 揭示页**：深黑底色（`#0C0D10` / `#000000`）+ 半透明玻璃态控件 + 白色高对比度前景。
- **图库与创作中心（`#gal`）**：冷白纸面（`#EEF0F3`）+ 纯白卡片（`#FFFFFF`）+ 墨黑主字（`#101114`）+ **唯一高饱和强调色：钴蓝 `#2F5BFF`**。

### 2.2 精确色彩表（Color Tokens）

| Token 命名建议 | Hex / RGBA 值 | 原型出处 | 用途说明 |
|---|---|---|---|
| `LumaBgLight` | `#EEF0F3` | `--bg` | 图库页背景（冷灰白纸面） |
| `LumaSurfaceLight` | `#FFFFFF` | `--paper` | 图库卡片（`.work` / `.make` / `.rec`）、图库顶栏按钮底色、Toast 底色 |
| `LumaInkLight` | `#101114` | `--ink` | 图库主标题、正文、图标主色、`make` 默认黑圆底（`.mi`） |
| `LumaMuteLight` | `#6B707A` | `--mute` | 图库副文本、时间戳、空状态、次要操作文字 |
| `LumaLineLight` | `#D9DDE3` | `--line` | 图片占位底色（`.tile`）、细分割线 |
| `LumaAccentBlue` | `#2F5BFF` | `--acc` | **唯一主题强调色**：图库未读/处理中圆点、GIF 创作入口圆底、揭示页主按钮（`收入图库`）、扫描光束辉光、`重试` 链接、GIF 循环激活态 |
| `LumaCameraBg` | `#0C0D10` | `.app` | 相机根容器背景 |
| `LumaPureBlack` | `#000000` | `#dt`, `#reveal` | 详情页、揭示页背景 |
| `LumaCamItemBg` | `#15171B` | `#arc .cam` | 弧形选择器未选中相机底色 |
| `LumaErrorCoral` | `#C2412D` | `.work .state.err` | 作品失败状态提示文字 |
| `LumaRecordRed` | `#FF3B30` | `#recBadge i`, `.recording` | 录像指示点、录制时中心快门外环描边 |
| `LumaRecordGlowRed` | `#FF554B` | `#arc.recording ::before` | 录制状态右上角呼吸红点 |
| `LumaGlassDark` | `rgba(11, 13, 16, 0.46)` | `.sheetbox` | 相机右上角快捷设置浮层背景（需配合模糊与细边框） |
| `LumaGlassTool` | `rgba(16, 18, 22, 0.55)` | `.rv-tool-group` | 揭示页底部工具条（尺寸/速度/循环）背景 |
| `LumaModalCard` | `rgba(31, 34, 40, 0.82)` | `.custom-card` | 自定义相机弹窗卡片背景 |
| `LumaOverlayScrim` | `rgba(0, 0, 0, 0.55)` | `.custom-modal` | 弹窗遮罩背景 |
| `LumaIconBgDark` | `rgba(255, 255, 255, 0.16)` | `.ibtn`, `.rvbar button` | 暗色界面圆形图标按钮、次要胶囊按钮底色 |
| `LumaActiveRingGlass` | `rgba(228, 235, 244, 0.16)` | `#arc .cam.active` | 中心选中相机外圈半透明玻璃环 |
| `LumaShutterWhite` | `#FFFFFF` -> `#E7E9EC` | `#arc .cam.active .cover` | 中心快门内圆径向微渐变（高光白到冷灰白） |
| `LumaGridLine` | `rgba(255, 255, 255, 0.34)` | `#grid i` | 取景器九宫格辅助线（1dp） |
| `LumaScrimTop` | `rgba(0, 0, 0, 0.45)` -> `transparent` (30%) | `.scrim` | 相机顶部渐变遮罩，保证顶栏图标可读性 |
| `LumaScrimBottom` | `transparent` (60%) -> `rgba(0, 0, 0, 0.55)` | `.scrim` | 相机底部渐变遮罩，衬托弧形相机盘 |

> **证件照背景预设色（揭示页工具栏）**：蓝底 `#438AD1`、白底 `#FFFFFF`、红底 `#D94B52`。

### 2.3 排版、圆角与空间尺寸规范

- **字体与字距**：中文字体遵循系统 `SansSerif`（Roboto / Noto Sans SC），原型明确要求 `letter-spacing: 0`（严禁负字距）。计时器（`00:00`）启用等宽数字（`fontFeatureSettings = "tnum"`）。
- **字号层级**：
  - 相机当前名称（`#camName`）：`22sp`, `FontWeight.Bold`
  - 页面标题（`图库`）：`18sp`, `FontWeight.Bold`
  - 顶栏品牌/时间提示（`Luma` / `#dtTime`）：`15sp`, `FontWeight.SemiBold`
  - 区块标题（`.sec`：最近素材 / AI 作品 / 创作 / 创作记录）：`14sp`, `FontWeight.Bold`
  - 按钮/Toast/作品名：`14sp`, `FontWeight.SemiBold`
  - 相机描述 / 空状态：`13sp`（描述行高 `1.5`，最大宽度 `280dp` 居中）
  - 卡片状态 / 创作宫格标签 / 角标：`12sp` / `11sp`
- **核心组件尺寸与圆角**：
  - 顶栏按钮（`.ibtn`）：`40dp × 40dp` 圆形，图标 `20dp`
  - 弧形相机非选中项：`68dp × 68dp` 圆形，边框 `1dp`（`white 28%`）
  - 弧形相机中心选中项：`100dp × 100dp` 玻璃外圈 + `78dp` 亮白内环（`5dp` 描边）+ `62dp` 中心实心快门圆钮
  - 图库最近素材（3 列）：间距 `6dp`，`1:1` 正方形，圆角 `10dp`
  - 图库作品卡片（2 列）：间距 `10dp`，外框圆角 `18dp`，内边距 `8dp`，封面 `3:4` 比例圆角 `12dp`
  - 图库创作快捷入口（4 列网格）：圆角 `14dp`，圆形图标 `44dp × 44dp`
  - 创作记录行（`.rec`）：圆角 `14dp`，内边距 `10dp`，缩略图 `52dp × 52dp`（圆角 `10dp`）
  - 揭示页底部操作栏：按钮高度 `44dp`，全圆角 `22dp`，主按钮（`收入图库`）占比 `1.6f`，次按钮各 `1f`

---

## 3. 原生技术栈选型（Android Native Plan）

建议采用全 Kotlin + Jetpack Compose 现代原生架构，避免 WebView 或混合框架，确保相机帧率与图像处理性能：

1. **UI 与导航**：
   - **Jetpack Compose + Material 3**（自定义 `LumaTheme` 覆盖色板，不使用默认紫色/莫兰迪色系）。
   - **Navigation Compose**：外层 `:app:LumaNavHost` 管理 `camera`、`library` 和 `create-camera`；`LibraryNavHost` 在 `library` 内管理 `cameras`（相机管理：轮盘预览、应用/解锁、拖动排序）、`gallery`、`moments`、`profile` 四个标签，以及 `album/{ref}`、`set/{id}?assetId={assetId}` 和 `moment/{key}` 详情路由。底栏只在四个标签根页显示，正中的应用图标按钮回到 `camera`，标签根页不再有顶部返回键（系统返回键仍回到相机）；相机仍是冷启动目的地，详情页返回保留图库栏目。
2. **相机与实时渲染**：
   - **CameraX**（`Preview` + `ImageCapture` + `VideoCapture`）。
   - **实时滤镜/参数相机预览**：推荐使用 CameraX `Preview` 绑定 `GLSurfaceView` 或 Compose `AndroidView` + **OpenGL ES 3.0 Shader**（或 AGSL `RuntimeShader` 于 API 33+，向下兼容 GLSL），保证取景预览与 `ImageCapture` 后处理使用同一套着色器参数，满足 PRD“拍摄结果与预览效果尽可能保持一致”。
3. **媒体处理与创作引擎（纯本地）**：
   - **图片切块**：`BitmapRegionDecoder` + `Canvas` 离屏裁剪，支持 `2×2`、`3×3`、`3×4`、`4×4`、横向/纵向及自定义比例（保存 `parameters_json` 以便再编辑）。
   - **GIF 合成**：视频/多图解码（`MediaMetadataRetriever` / `MediaCodec`） + 高效 GIF 编码器（如开源 `android-gif-drawable` / 轻量 `AnimatedGifEncoder` 或 `libwebp` 动图回退 + 标准 GIF89a 编码，严格控制采样帧率与尺寸防止 OOM）。
   - **视频抽帧**：`MediaMetadataRetriever`（精准关键帧/时间点抽取）或 `MediaExtractor` + `MediaCodec`（连续动作高频抽帧）。
   - **后台任务调度**：**WorkManager** + Kotlin Coroutines，负责异步合成 GIF、视频抽帧与长耗时滤镜渲染，任务状态实时写入 SQLite `creative_work.status`（`1=处理中`、`2=完成`、`3=失败`），使相机左上角图库红点实时同步。
4. **本地数据持久化**：
   - **Room**（或 **SQLDelight**）严格映射 `/Users/kika/code/android_project/project/Luma/docs/database/schema.sql` 中的 `media_asset`、`camera_profile`、`creative_work`、`creative_work_asset` 四张 `STRICT` 表及触发器/索引。
   - 注意：`schema.sql` 要求 SQLite 3.37+（支持 `STRICT` 表），Android 14+ 系统自带满足，为兼容 Android 10–13（API 29–33），建议使用 `sqlite-android`（Requery/requery-sqlite 或 SQLite bundled）或 Room 搭配兼容层；若使用系统 SQLite 需在建表脚本做版本兼容处理。**推荐优先在计划中明确采用 bundled SQLite（如 `androidx.sqlite:sqlite-bundled`）以 100% 兼容 `STRICT` 语法与局部索引。**
5. **依赖注入与异步**：
   - **Hilt** + `ViewModel` + `StateFlow`（单向数据流 UDF）。
6. **导出**：
   - 导出使用 `MediaStore`（API 29+ `Scoped Storage`，写入 `Pictures/Luma` 或 `Movies/Luma`）与 `FileProvider` 系统分享。
   - 当前版本不接入激励广告，导出无门禁。

---

## 4. 分阶段开发实现步骤（给 Claude Sonnet 5.5 的执行清单）

请 Claude Sonnet 5.5 严格按以下 **Phase 0 → Phase 6** 顺序推进，每完成一个阶段进行编译与基础验证，不跨阶段堆砌半成品。

### Phase 0：工程初始化与依赖基线
1. 在当前仓库根目录下初始化标准多模块 Android Gradle 项目（Kotlin DSL `build.gradle.kts`，`compileSdk = 35`，`minSdk = 26`，`targetSdk = 35`），并在 `settings.gradle.kts` 注册 `build-logic` 与 `core/*`、`feature/*` 子模块。
2. 在 `build-logic/convention/` 下抽取公共约定插件（如 `luma.android.application`、`luma.android.library`、`luma.android.compose`、`luma.android.hilt`），避免各子模块重复配置编译选项。
3. 配置 `gradle/libs.versions.toml`，引入：Compose BOM、Navigation Compose、Hilt、CameraX（`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-video`, `camera-view`）、Coil（图片与 GIF 异步加载）、WorkManager、Coroutines、Kotlinx Serialization（解析/生成 `config_json` 与 `parameters_json`）、Bundled SQLite / Room。
4. 在 `app/src/main/AndroidManifest.xml` 声明 `CAMERA`、`RECORD_AUDIO`、`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`（及低版本 `READ_EXTERNAL_STORAGE`）权限与 `FileProvider`。

### Phase 1：设计系统与本地数据层落地
1. **Design System 模块（`:core:designsystem`）**：
   - 将第 2 节中的所有色彩 Token、字号层级、圆角常量编码为 `LumaColors`、`LumaTypography`、`LumaShapes`。
   - 提供 `DarkCameraSurface` 与 `LightGallerySurface` 两套语义局部容器样式。
2. **文件存储管理（`:core:storage`）**：
   - 规划 `filesDir/originals/`、`filesDir/outputs/`、`filesDir/thumbnails/`、`filesDir/temp/`。
   - 实现系统相册图片/视频导入时**强制拷贝至应用私有目录**的方法，返回相对路径，严禁持久化临时 `content://` URI。
3. **数据库与领域模型层（`:core:model` & `:core:database`）**：
   - 落地 `schema.sql` 中的 4 张表、索引与 `updated_at` 触发器。
   - 实现事务性服务方法：删除 `creative_work` 时检查是否还有其他作品引用输出文件；删除 `media_asset` 前校验引用保护；限制用户自定义相机最多 8 台。
   - 预置内置 `camera_profile` 种子数据：原生相机（`native`）、抠图（`cutout`，`camera_kind = 2`）、朋友圈九宫格（`nine-grid`）、GIF 动图（`gif`），均为 enabled=1、unlocked=1；`schema.sql` 版本为 `user_version = 5`，旧库由 `Migrations.kt` 升级。

### Phase 2：相机首页与核心动效（高优先级）
对应原型 `#cam` 与 `#sheet`，这是用户第一眼体验：
1. **全屏实时取景器**：
   - 集成 CameraX 预览，叠加九宫格辅助线（`rgba(255,255,255,0.34)`, `1dp`）与上下渐变遮罩（`.scrim`）。
   - 支持双指捏合变焦（`1.0x – 3.0x`），状态同步至 CameraX `ZoomState`。
2. **弧形效果相机选择器（`ArcCameraSelector.kt`）**：
   - 用 Compose `Canvas` / 自定义 `Layout` + `Animatable` 精确复刻原型中的弧形几何算法：
     - 半径 `R = 300dp` 级别比例换算（随屏幕宽度自适应），角度步进 `15°`。
     - `x = sin(a) * R`，`y = (1 - cos(a)) * R * 0.95`，缩放 `1 - min(|d|, 3) * 0.13`，透明度 `1 - min(|d|, 3) * 0.28`。
     - 支持左右拖拽实时跟随（无阻尼延迟）、松手后弹簧吸附到最近相机项、点击两侧相机平滑居中。
   - 中心选中项形态：外圈玻璃环 + `5dp` 白环 + `62dp` 径向渐变快门圆钮。
   - 交互语义：**短按中心相机拍照**；**长按（>450ms）开始录像**，外环变红 `#FF3B30` 并呼吸闪烁，顶部出现 `00:00` 计时胶囊（`#recBadge`），再次点击停止录制。
   - 切换相机时显示 `camName` + `camDesc`，停止拖动 `1.4s` 后渐隐。
3. **顶栏与右上角快捷浮层（`#sheet`）**：
   - 左上角图库按钮：有处理中任务时蓝色圆点（`#2F5BFF`）呼吸闪烁；有未读完成作品（`viewed_at IS NULL`）时常亮蓝点。
   - 右上角 `⋯` 展开半透明快捷条：前后镜头切换、闪光灯开关、变焦 `− / +`、以及自定义相机入口（V1.0 可用于创建自定义参数滤镜相机，保留 Prompt 字段供 V1.1 扩展）。
4. **成像与收纳动效**：
   - 闪光灯开启拍照时触发白色全屏瞬闪（`320ms` 淡出）。
   - 普通拍照保存后触发原型中的 **Magic Lamp 收缩飞入动效**（缩放至 `0.12f` 并向左上角图库图标位移淡出），然后提示“已保存到图库”。

### Phase 3：实时效果滤镜管线
1. 定义参数型效果相机的 `config_json` 结构（如色温、饱和度、对比度、暗角、颗粒度、复古暖调矩阵）。
2. 实现 GLSL 片元着色器（用于实时取景预览）与同参数图片渲染器（用于拍照后生成与预览一致的成品图），确保“所见即所得”。

### Phase 4：三大核心本地创作能力
> **现状**：独立的切块 / GIF / 抽帧工作台（`studio-*` 模块）已移除；九宫格与 GIF 由内置相机拍摄后在后台生成，也可在集合详情中用相机轮盘对任意一张再创作。以下为原始规划，仅供参考。

1. **图片切块（`Splitter`）**：
   - 保留原型中“九宫格”一键直出体验的同时，按 PRD 第五章扩展：支持 `2×2`、`3×3`、`3×4`、`4×4`、单向横切/纵切、自定义行列数与不等比例拖拽调整。
   - 在 `creative_work.parameters_json` 中保存原图 ID 与切块网格配置，支持在图库中“再编辑”时还原切割线。
2. **GIF 动图与短时动态影像（`GifStudio`）**：
   - 支持两种入口：相机长按录像直接转 GIF，或从图库选择已有视频/多张照片合成。
   - 支持参数调节：视频起止裁剪区间、播放速度（`0.7x / 1.0x / 1.5x` 及自定义）、循环/单次播放、帧率与输出分辨率控制。
   - 支持输出为 GIF 或 MP4（不强制所有动态作品转 GIF）。
3. **视频录制与视频抽帧（`VideoExtractor`）**：
   - 支持录制与系统视频导入。
   - 实现按固定时间间隔抽帧、按指定时间点抽帧、连续动作序列抽帧。
   - 抽帧结果作为 `media_asset`（output 角色）保存，并支持一键流转至图片切块或 GIF 制作。

### Phase 5：揭示预览页与本地作品库
> **现状**：揭示页（`reveal` 模块）已移除，拍照后以神灯动画收入图库；图库改为相册优先：首页是相册（全部 / 最近 / 自建相册，官方风格相册已在数据库 v4 移除，一个照片集最多属于一个自建相册），相册页以叠放卡片浏览照片集并可多选迁移、分享、删除；点击集合进入集合详情翻页浏览、再创作、上滑删除与撤销。以下为原始规划，仅供参考。

1. **揭示与编辑预览页（`RevealScreen`）**：
   - 进入时播放原型中的**水平扫描光束揭示动效**（`#2F5BFF` 辉光扫描线从左至右扫过，`1.5s`）。
   - 根据作品类型动态切换预览模式与底部悬浮工具条：
     - 九宫格切块预览（带序号角标 `1..9` 及多布局预览）
     - GIF 动图预览（速度与循环实时切换）
     - 单图/滤镜对比预览
   - 底部操作栏：`保存`（触发导出门禁）、`分享`（触发导出门禁后系统分享）、`收入图库`（触发飞入收起动效并跳转图库）。
2. **本地作品库（`GalleryScreen`）与原图详情（`OriginalDetailScreen`）**：
   - 严格对齐原型结构：最近素材（3 列网格，标注视频标签与衍生作品数角标） → 作品列表（2 列 `3:4` 卡片，区分处理中呼吸态、失败态+原图保留提示+一键重试、已完成未读蓝点） → 创作快捷入口（切块、GIF、抽帧、自定义相机） → 创作记录列表（快速保存、分享、再编辑）。
   - 点击最近素材进入 `OriginalDetailScreen`：全屏展示原图，底部横向滑动展示该原图衍生出的所有作品与状态。

### Phase 6：导出与全链路验收
1. **导出**：
   - 点击“保存”直接写入系统相册；若作品包含多张切块图或抽帧序列，作为**单次批量导出任务**写入。
   - 点击“分享”通过 `FileProvider` 调起系统分享面板。
   - 导出失败时给出明确 Toast 提示，作品仍可在 App 内预览与再编辑。
2. **验证清单**：
   - 相机冷启动直接进入可拍状态，无弹窗遮挡。
   - 连续快速拍照 5 次及后台合成 GIF 时切换相机，UI 帧率稳定且图库角标状态准确。
   - 切块/GIF 生成失败模拟测试：原图完好保留，点击重试可恢复完成。
   - 导出后在系统相册可见，批量作品一次写入完整。

---

## 5. 推荐 Android 多模块工程结构（可扩展架构）

为支撑 V1.0 本地创作闭环及后续 V1.1 AI 创意相机、更多特效/商用能力扩展，采用 **`app` 壳工程 + `feature/*` 业务层 + `core/*` 基础能力层 + `service/*` 独立系统服务** 的多模块架构（`feature` 之间禁止直接相互依赖）：

```text
Luma/
├── app/                        # 宿主壳工程：LumaApplication、MainActivity、LumaNavHost、全局 DI 组装
├── feature/                    # 产品功能
│   ├── camera/                 # 相机首页：CameraX 取景、ArcCameraSelector、QuickSheet、MagicLampFx
│   ├── gallery/                # 照片时间线、相册首页、多选、时刻图集和照片集再创作
│   └── settings/               # 我的：主题、语言、版本与隐私说明
├── core/                       # 公共基础能力
│   ├── common/                 # 协程 Dispatcher、Result 封装、通用扩展（纯 Kotlin）
│   ├── model/                  # 领域模型（纯 Kotlin），按领域分包：media/ camera/ work/
│   ├── data/                   # Repository 实现与创作处理：repository/ processor/ scheduler/ di/
│   ├── database/               # Bundled SQLite：dao/ mapper/ sql/ seed/ 与 LumaDatabase
│   ├── designsystem/           # Color/Type/Shape、LumaTheme、通用动效/Toast 组件、神灯动画
│   ├── ui/                     # 多语言文案辅助：内置相机名称/说明、作品类型名、错误代码翻译、相机轮盘（相机页与集合详情共用）
│   ├── camera/                 # 相机系统能力（预留）
│   ├── media/                  # GIF 编码、视频信息与抽帧
│   ├── image/                  # 图像处理引擎：BitmapLoader、BitmapSplitter、EffectRenderer
│   ├── sensor/                 # 设备方向（横竖持握，界面文字随之旋转）与环境光传感器
│   └── storage/                # 应用私有目录（LumaFileStore）、MediaStore 导出、FileProvider
├── service/                    # 独立系统服务
│   └── worker/                 # WorkManager 后台创作调度与进度回写
├── build-logic/                # Gradle 约定插件（Application/Library/Compose/Feature）
├── docs/
├── gradle/                     # libs.versions.toml 与 wrapper
├── AGENTS.md
├── settings.gradle.kts
├── build.gradle.kts
└── gradle.properties
```

**模块依赖原则**：
1. `:feature:*` 只允许依赖 `:core:*` 与 `:service:*` 中的接口，禁止业务模块之间直接引用；页面跳转与参数传递统一由 `:app` 中的 `LumaNavHost` 协调。
2. `:core:*` 不得依赖 `:feature:*`；`:service:*` 可依赖 `:core:*`，不得依赖 `:feature:*`。
3. `:core:model` 与 `:core:common` 保持纯 Kotlin，方便单元测试。
4. 每个实体、DAO、Repository 单独一个文件，放入对应领域子包，不再使用 `Models.kt`、`Daos.kt` 这类聚合文件。
5. 扩展 V1.1 AI 创意相机、或更多创作工具时，只需新增或替换对应 `:feature:*` / `:service:*` 实现，无需改动相机核心与数据基座。

请 Claude Sonnet 5.5 在实际编码前，先读取 `/Users/kika/code/android_project/project/Luma/docs/database/schema.sql` 与本指南，确保数据表字段与枚举值零偏差落地。
