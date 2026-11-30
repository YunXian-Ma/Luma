# AI 自定义相机（无大模型阶段）设计

- 日期：2026-11-30
- 依据：[AI 自定义相机架构说明](../../architecture/architecture.md)（文档停在 5.1，后续章节未写；本设计补出工作流与本地执行层）
- 范围：把架构里不依赖大模型的部分全部做出来并测试，AI 与素材生成先用假实现跑通整条链路。

## 一、意图与为什么

用户用一句话（可加参考图）描述想要的相机，系统组出一台能在取景和拍照里真正使用的相机。架构文档的核心思想：**让用户描述创意，让 AI 组织创作过程，让 Android 承担最终的相机运行与图像处理。**

大模型的 base_url 和 key 之后才会提供。现在要先把"AI 之外的一切"做扎实：工具协议、素材处理接口、素材管理、工作流格式与执行引擎、相机保存与运行、创建界面。这样接入真实模型时只需要补两个实现（编排者、素材适配器），其余不动。

## 二、目标、非目标、反目标

**目标**
- 对话式创建：输入文字 → 看到 AI 的工具调用进度和生成的素材 → 试拍预览 → 命名并保存。
- 保存后的相机出现在拍摄轮盘里，取景时能看到调色效果，拍照后得到按工作流合成的成片（原图 + 素材的拼接关系是重点）。
- 全链路有测试：工作流校验、像素合成、工具调度、假 AI、假素材、数据库迁移。
- 假 AI 与假素材走真实的接口与调度路径，不是绕过去的捷径。

**非目标**
- 不接任何网络服务，不请求 `INTERNET` 权限，不做 base_url / key 配置界面与密钥存储。
- 不做云端素材处理适配器、参考图的真实理解、GIF/视频工作流。
- 不改变已有的内置相机与已创建的参数效果相机（`EFFECT`）的行为。

**反目标（即使技术上能跑也算失败）**
- 假 AI 的回复被用户当成真实模型输出；创建界面必须明确标出"演示模式"。
- 工作流依赖某个具体模型或某个具体素材来源（违反适配器原则）。
- 为了让测试好写而把引擎做成只能在设备上跑。
- 拍照覆盖或破坏原图（原图只读，成片是新作品，沿用现有"照片集"机制）。

## 三、约束

- 模块边界：`:feature:*` 只依赖 `:core:*` 与 `:service:*` 且互不依赖；`:core:*` 不依赖 `:feature:*` 与 `:service:*`；导航由 `:app` 组装。
- 一个实体/DAO/仓库一个文件，按领域分包；不用 `Models.kt` 之类的汇总文件。
- 界面文案不写死在 Kotlin 里：英文在 `res/values`，中文在 `res/values-zh`；核心层抛 `LumaException(LumaError.X)` 并持久化错误码，界面负责翻译。
- 改动 `docs/database/schema.sql` 必须同步 `PRAGMA user_version`、`Migrations.kt` 的迁移步骤和 `CURRENT_VERSION`，并运行 `sqlite3 :memory: < docs/database/schema.sql` 与 `python docs/database/verify_migrations.py`。
- 本地优先：素材、相机配置与成片全部存放在应用私有存储，拍摄日常不依赖网络。
- 现有取景机制：取景实时只做得起廉价的逐帧处理（色彩矩阵）；人像分割已有的做法是拍后后台处理。

## 四、候选做法

| | 做法 | 取舍 |
|---|---|---|
| **A（选定）** | 有序节点列表的工作流 + 本地合成引擎；假 AI 按关键词选配方并真的走工具调度；假素材适配器用代码生成图片 | 贴合架构（工具调用、素材引用、节点关系），像素运算写成纯 Kotlin，JVM 里就能测；节点只能引用更早的节点，没有环 |
| B | 真正的节点图（DAG，多输入多输出） | 更灵活，但校验、界面、调试都更重，本阶段用不上，需要时可从 A 升级 |
| C | 只在现有调色配置上叠加图层 | 最省事，但没有工具调用、素材管理和工作流，对不上架构，之后要重做 |

用户已选 A。

## 五、设计

### 5.1 流程与分层

```text
用户文字 + 参考图
      │
      ▼
 CameraArchitect（编排者接口）──────────► 事件流：思考 / 工具调用 / 工具结果 / 提问 / 最终方案
      │ 工具调用
      ▼
 ToolDispatcher ── ToolRegistry（工具名、参数校验）
      │
      ▼
 AssetProcessingService（素材处理接口）
   ├─ ProceduralAssetService（假素材，本阶段）
   ├─ 图像模型适配器（以后）
   └─ 云端服务适配器（以后）
      │ 素材像素
      ▼
 AssetManager ── 存文件 + camera_asset 表 + 分配素材 ID
      │
      ▼
 CameraWorkflow（最终方案 JSON）→ 校验 → 保存为 camera_profile
      │
      ▼
 WorkflowEngine（取景：调色；拍照后：完整合成）
```

### 5.2 模块划分（我的决定；调研后修订）

| 模块 | 类型 | 内容 |
|---|---|---|
| `:core:workflow`（新建） | 纯 Kotlin | 工作流格式、解析与校验、限额常量；不含任何图像运算 |
| `:core:creation`（新建） | Android 库 | `CameraArchitect` 接口与 `ScriptedArchitect`（假 AI）、`ToolRegistry`/`ToolDispatcher`、`AssetProcessingService` 接口与 `ProceduralAssetService`（用 `Canvas` 画假素材）、`PromptSource` 与提示词渲染（见第七节） |
| `:core:image` | Android | `WorkflowEngine`：用 `android.graphics.Canvas` 合成（`PorterDuffXfermode`、`Matrix`、`ColorMatrix`）；`SubjectSegmenter` 由现有 ML Kit 抠图实现 |
| `:core:database` / `:core:data` | Android | `camera_asset` 表与 DAO；`AssetManager`、`CameraCreationRepository`；`WorkProcessor` 支持工作流相机 |
| `:feature:camera` / `:feature:gallery` | Android | 取景运行时（调色、装饰叠加）；对话式创建界面 |

调研前我计划用纯 Kotlin 写一套像素运算引擎，只为了能在 JVM 里测试。调研表明 Robolectric 的 `NATIVE` 图形模式可以在 JVM 里跑真正的 `Canvas` 与 `Bitmap`，所以改用平台自带的合成能力，不再自己写混合、缩放、模糊这些运算。

### 5.3 工作流格式（我的决定，细节留给实现者）

保存在 `camera_profile.config_json`，形如 `{"workflow": {...}}`。核心是**有序节点列表**，每个节点有 `id`、`type`、`inputs`（引用 `photo` 或更早节点的 id）和参数；最后一个节点的结果就是成片。

| 节点类型 | 输入 | 作用 |
|---|---|---|
| `subject` | `photo` | 用分割得到人物，输出带透明背景的人物层 |
| `asset` | — | 放入一张素材（`assetId`），参数含铺满方式 `cover`/`contain`/`stretch` |
| `glow` | 人物层 | 按人物轮廓向外扩散出光晕（颜色、半径、强度） |
| `blend` | 底层、顶层 | 把顶层放到底层上：混合模式 `normal`/`screen`/`add`/`multiply`、不透明度，以及位置（相对画面或相对人物外框的锚点、缩放、旋转） |
| `grade` | 任一层 | 色彩参数，字段与现有 `EffectConfig` 一致 |

校验规则（均由 `core:workflow` 完成并有测试）：节点 id 唯一；引用只能指向更早的节点或 `photo`；所有 `assetId` 必须存在；参数在合法范围内；节点数 ≤ 12，每台相机素材数 ≤ 8；最终输出节点必须存在。

### 5.4 工具协议与编排者

- 工具首批只有 `generate_asset`（素材类型 `background`/`decoration`/`glow_texture`、风格、描述、尺寸、可选参考素材 ID）和 `list_assets`。`ToolDispatcher` 按名字找到工具、校验参数，返回 `ToolResult`（成功：素材 ID、类型、尺寸、状态；失败：语言无关的错误码）。
- `CameraArchitect.design(request)` 返回事件流：`Thinking`、`ToolCalled`、`ToolResult`、`Question`（需要用户补充）、`Final`（名称、描述、工作流）。事件里的文字用"文案键 + 参数"表示，由界面翻译成当前语言，这样真实模型接入后也能直接给出自由文本。
- `ScriptedArchitect`（假 AI）：按关键词匹配配方（日系动漫/樱花、赛博/霓虹、蓝色能量、复古胶片、兜底配方），依次调用 `generate_asset`，再用返回的素材 ID 组装工作流。描述过短或无法匹配时，会先抛出一个 `Question`，用来验证提问路径。

### 5.5 假素材适配器

`ProceduralAssetService` 用 `Canvas` 按风格调色板画图：渐变背景、樱花花瓣、霓虹环与光斑、柔光贴图。同样的输入给出同样的结果（固定随机种子）。接口返回位图和尺寸，由 `AssetManager` 编码保存。其图像规格来自 `prompts/asset_generation/` 的模板渲染结果，这样假实现和以后的真实图像模型吃的是同一份请求。以后换成图像模型或云端服务，只需要新增适配器。

### 5.6 素材管理与数据库（我的决定）

- 新表 `camera_asset`（schema v6）：素材 ID、所属相机（草稿阶段为空）、素材类型、相对路径、宽高、描述、生成它的适配器键、创建时间。文件放在新的 `assets/` 目录（`StoreDir.ASSETS`）。
- 生命周期：创建过程中生成的素材先挂在草稿上；保存相机时归属到该相机；删除相机时一并删除素材文件和记录；放弃创建的草稿素材由现有孤儿文件清理机制回收。
- 相机保存：`profile_origin = 1`，`camera_kind = AI`（现有取值 2），`base_camera_profile_id` 指向原生相机（满足现有约束），`config_json` 存工作流。自定义相机上限仍为 8 台。

### 5.7 相机运行时（我的决定）

- **取景**：只做廉价的部分，即工作流中 `grade` 节点合并出的色彩矩阵（沿用现有 `EffectRenderer.colorMatrix` 机制），以及不依赖人物分割的 `asset` 叠加层（作为 Compose 叠加层画在预览上）。依赖分割的节点（`subject`、`glow`、替换背景）在取景里不出现。
- **拍照**：先保存原图并建立照片集，再入队一个后台作品，沿用现有拍后处理模式；作品记录相机快照，历史作品不受之后修改影响。成片加入同一照片集，原图不动。
- 工作流相机在"再创作"（照片集页的轮盘）里同样可用于图片素材。

### 5.8 创建界面（我的决定）

「新建相机」页从"选基础相机 + 填名字"改为对话式：输入框 + 参考图选择（用图片选择器，复制进应用私有存储）；消息列表显示用户文字、AI 状态（带素材缩略图的工具进度）和待回答的提问（快捷回复按钮）；最后是试拍预览卡片，对最近一张原图运行工作流，图库里没有照片时用一张代码画的示例人像；最后可改名并保存。页面顶部有"演示模式"标识。已有的参数效果相机不受影响。

### 5.9 测试（本阶段的验收线）

全部为 JVM 单元测试，不依赖设备。逻辑类（校验、调度、假 AI、提示词）是普通 JUnit；用到 `Canvas` 的（引擎、假素材）用 Robolectric `@GraphicsMode(NATIVE)`：

- 工作流：解析与序列化往返；非法引用、重复 id、缺失素材、参数越界、节点过多、没有输出节点等被拒绝。
- 合成：各混合模式在小尺寸位图上的像素值、缩放与锚点位置、光晕随人物轮廓扩散。
- 引擎端到端：用小尺寸合成照片和假的矩形分割结果，断言"人物区域保留原图、其余区域显示背景素材、装饰素材落在人物外框的指定位置"。
- 工具调度：未知工具、参数错误、成功结果的形状。
- 假 AI：关键词到配方、兜底配方、提问路径；最终工作流能通过校验，其中引用的素材都由真实的 `generate_asset` 调用产生。
- 假素材：尺寸正确、同输入同输出、带透明度的素材确有透明像素。
- 提示词：每个占位符都有值、渲染后无残留；注册表里每个工具都有对应的描述文件；示例里的工作流都能通过校验器。
- 数据库：`verify_migrations.py` 覆盖 v5 → v6 与新表；`schema.sql` 可在 SQLite 3.37+ 中执行。
- 设备上的冒烟检查（不是自动化测试）：创建一台相机 → 在轮盘选中 → 取景看到调色 → 拍照得到成片 → 删除相机后素材文件消失。

### 5.10 审阅后补充（均为我的决定）

- **照片里没有人物**：含 `subject` 节点的工作流与现有抠图相机一致，作品以 `NO_PERSON` 失败，界面显示对应提示，可重试；试拍预览卡片显示同样的提示。引擎对空分割结果直接报错，不做静默降级。
- **删除相机与素材**：已完成的作品不再需要素材，处理中或失败（可重试）的作品需要。删除相机时，该相机的素材记录变成"无所属"，文件暂时保留；启动时的清理按"没有任何处理中或失败作品的快照引用它"才删除素材文件和记录（按 `assetId` 在作品快照里查找）。冒烟检查相应改为"删除相机后，没有未完成作品引用的素材在下次清理后消失"。
- **与旧的创建流程的关系**：新的对话式页面是「新建相机」的主入口；旧的"选基础相机 + 命名"流程保留为页面底部的"手动创建（仅调色）"入口，继续创建 `EFFECT` 相机，原有页面不改。演示模式的创建器所有构建都带，页面上始终显示"演示模式"标识。

### 5.10b 删除相机（用户要求，补充）

- 只有用户自建的相机可以删除；内置的四台相机已锁定，界面上没有删除入口，数据层也拒绝（`CAMERA_BUILT_IN`）。旧的参数效果相机属于自建，可以删除。
- 删除前确认；删除后历史作品保留，其 `camera_profile_id` 置空（主键会被复用，不置空会错挂）；该相机的素材转为"无所属"，按 5.10 的清理规则回收；轮盘上唯一的相机不能删（沿用 `CAMERA_LAST_APPLIED`）。

### 5.11 以后再做（不在本阶段）

接入 DeepSeek 与图像模型（新增 `CameraArchitect` 与 `AssetProcessingService` 的实现，选型见第六节；会用 Ktor 的测试引擎对着假服务器先测一遍请求与工具循环）、base_url/key 配置与安全存储、放开 `INTERNET` 权限并调整 Manifest 隐私检查（`verifyDebugPrivacy`/`verifyReleasePrivacy` 目前禁止网络权限）、云端适配器、GIF/视频工作流、取景时的实时人物分割、相机分享。

## 六、技术选型（调研结论）

原则：能用现成的就不自己写。调研由独立调研完成，关键事实我已抽查（Maven Central 的版本、DeepSeek 视觉文档）。

| 需要 | 选用 | 版本 | 许可 | 本阶段用吗 |
|---|---|---|---|---|
| 访问文本/视觉模型和图像生成接口（可自定义 base_url，支持工具调用、图片输入、流式、`/images`） | `com.aallam.openai:openai-client` + `io.ktor:ktor-client-okhttp` | 4.2.0 + Ktor 3.6.2 | MIT / Apache-2.0 | 否，接模型阶段加 |
| 备选：自带 DeepSeek 推理内容处理的代理框架 | JetBrains Koog `prompt-executor-*` | 1.4.0（已在 Maven Central） | Apache-2.0 | 否 |
| 合成、缩放、混合、调色 | `android.graphics`（`PorterDuffXfermode`、`Matrix`、`ColorMatrix`） | 平台自带 | — | 是 |
| JVM 里测试 `Canvas`/`Bitmap` | Robolectric `@GraphicsMode(NATIVE)` | 4.18.1（稳定版） | Apache-2.0 | 是 |
| 从 `@Serializable` 类生成工具参数的 JSON Schema | `org.jetbrains.kotlinx:kotlinx-schema-json` | 0.6.0 | 待核对 | 是（生成工具定义） |
| 校验模型返回的 JSON | `kotlinx.serialization` 严格解码 + 自己的语义校验 | 已有 | — | 是 |
| 用户 API key 的存放 | Android Keystore + Tink（`tink-android`）+ DataStore | 1.24.0 / 1.3.0 | Apache-2.0 | 否 |

要点与取舍：
- **客户端**：选 openai-client 而不是 Koog，因为它同时覆盖 chat 和 `/images`（Koog 没有图像生成封装），MIT，体积小；工具循环自己写一个带步数上限的小循环。Koog 要求更新的 Kotlin/协程/序列化版本，还会拉高现有依赖。已知风险：openai-client 对非 OpenAI 形状的响应反序列化较严格；发送 DeepSeek 专有参数（如关闭思考模式）需要 Ktor 拦截器。
- **DeepSeek 事实**：`https://api.deepseek.com`，模型 `deepseek-flash` 支持图片输入（JPEG/PNG/GIF/WebP，data URL 或链接）和工具调用，`deepseek-v4-pro` 不支持图片。思考模式默认开启，带工具时必须把 `reasoning_content` 在后续请求里原样带回，否则返回 400。用户给的 base_url 可能是别家，接入时先探测能力，必要时用单独的视觉模型看参考图。
- **图像生成**：`POST /v1/images/generations`，`background=transparent` 可要求透明背景 PNG，返回 `b64_json`；生成后要检查透明通道。生成光晕、花瓣时可以用纯黑底配合 `screen`/`add` 混合，不依赖透明；其他素材可要求纯色底再做色键抠除（以后再定）。
- **人像分割**：继续用现有的 ML Kit 自拍分割（内置、离线）。ML Kit 的主体分割需要下载模型，MediaPipe 的模型按类别划分，都不换。
- **取舍**：用 `Canvas` 合成换来的是少写很多代码和更快的原生运算，代价是测试依赖 Robolectric。若它在本机的 AGP 9 / JDK 17 下跑不通，退路是改成设备上的仪器测试，或回到纯 Kotlin 像素运算。**因此计划的第一步是一个很小的验证：Robolectric 跑通一次 `Canvas` 混合。**

## 七、提示词目录（我的决定）

提示词是产品的一部分，要像代码一样可审阅、可测试、可替换，所以放进专门的目录，不写死在 Kotlin 字符串里。Android 端读 `assets`（比从类路径读资源可靠），JVM 测试直接按路径读同一个目录：

```text
core/creation/src/main/assets/prompts/
├── README.md                          约定：命名、占位符、版本、如何改
├── camera_architect/                  编排者（DeepSeek）的提示词
│   ├── system.v1.md                   角色、工作流格式与限额、工具使用规则、输出约定、{{user_locale}}
│   ├── tools/generate_asset.v1.md     工具与各参数的描述（也是提示词）
│   ├── tools/list_assets.v1.md
│   └── examples/*.json                少样本：用户请求 → 工具调用 → 最终工作流
├── asset_generation/                  图像模型的提示词模板
│   ├── background.v1.md               {{style}} {{description}} {{aspect}} …
│   ├── decoration.v1.md               含"透明背景"要求
│   └── glow_texture.v1.md             含"纯黑底"要求
└── recipes/*.json                     假 AI 的配方（关键词 → 素材规格 → 工作流），不发给任何模型
```

约定：
- 提示词正文用英文，用户语言通过 `{{user_locale}}` 一行指令告诉模型；占位符写 `{{name}}`，渲染器约 20 行代码，缺值或残留都报错。
- 文件名带版本号（`v1`）；修改语义时新增 `v2` 而不是原地改，便于回溯同一台相机是怎么生成的。
- `PromptSource` 接口隔离读取方式，真实模型接入后不改调用方。
- 测试（见 5.9）保证提示词、工具注册表和工作流校验器三者不脱节：示例里的工作流必须能通过校验器。

## 八、留给实现者决定

工作流 JSON 的具体字段名与版本号；缩放与模糊用 `Canvas`/`Matrix`/`BlurMaskFilter` 的具体组合；假配方的具体配色与素材样式；示例人像的画法；成片输出为 JPEG 还是 PNG；对话界面的具体布局与动效；`camera_asset` 的索引。
