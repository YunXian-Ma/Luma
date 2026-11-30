# AI 自定义相机（无大模型阶段）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 用假 AI 和代码生成的假素材，把"一句话 → 工具调用 → 工作流 → 保存相机 → 取景与拍照真正用上"整条链路做通并通过测试。

**Architecture:** 工作流是有序节点列表（`subject`/`asset`/`glow`/`blend`/`grade`），格式与校验在纯 Kotlin 的 `:core:workflow`；`:core:image` 用 `android.graphics.Canvas` 合成并用 Robolectric `NATIVE` 在 JVM 测试；`:core:creation` 放工具协议、假 AI、假素材、提示词；数据与素材由 `:core:data` 持久化，创建界面在 `:feature:camera`。

**Tech Stack:** Kotlin 2.4.10、android.graphics、Robolectric 4.18.1、kotlinx.serialization、`org.jetbrains.kotlinx:kotlinx-schema-generator-json:0.6.0`、SQLite（schema v6）、Compose。

**Spec:** `docs/superpowers/specs/2026-11-30-ai-custom-camera-design.md`（同时参考 `docs/architecture/architecture.md`）

## Global Constraints

- 模块边界：`:feature:*` 只依赖 `:core:*`/`:service:*` 且互不依赖；`:core:*` 不依赖 `:feature:*`/`:service:*`；导航由 `:app` 组装。
- 一个实体/DAO/仓库一个文件，按领域分包；不用 `Models.kt` 之类汇总文件。
- 界面文案不写死在 Kotlin：英文 `res/values/strings.xml`，中文 `res/values-zh/strings.xml`；核心层抛 `LumaException(LumaError.X)` 并持久化错误码，界面用 `localizedText()` 翻译（`LumaError` 新增值必须同时补 `core/ui` 的中英文字符串和 `LocalizedText.kt` 的 `when` 分支）。
- 改 `docs/database/schema.sql` 必须同步 `PRAGMA user_version`、`Migrations.kt` 步骤与 `CURRENT_VERSION`，并运行 `sqlite3 :memory: < docs/database/schema.sql` 与 `python docs/database/verify_migrations.py`。
- 本地优先：素材、相机配置、成片存放在应用私有存储；本阶段不请求 `INTERNET`，不接任何网络服务，不做 key 配置界面。
- 原图只读；成片是新作品，进入同一照片集。
- 工作流限额：节点数 ≤ 12；每台相机素材数 ≤ 8；自定义相机仍 ≤ 8 台（`Limits.MAX_CUSTOM_CAMERAS`）；名称 ≤ 18（`Limits.CAMERA_NAME_MAX`）。
- 创建页必须始终显示"演示模式"标识；旧的"选基础相机 + 命名"流程保留为页面底部的"手动创建（仅调色）"入口，`CreateCameraScreen` 本身不改。
- 提交信息用 Conventional Commits，末尾加 `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`；每个任务单独提交；设备测试只用连接的测试机，不用模拟器。

## Review Focus

1. 用户文字里含 `{{x}}` 这类占位符：渲染提示词时不得被再次展开（Task 3 测试）。
2. 模型/配方给出的工作流含 NaN、负半径、重复 id、13 个节点、指向不存在素材：校验必须拒绝而不是崩溃（Task 2 测试）。
3. 照片里没有人物：含 `subject` 节点的工作流以 `NO_PERSON` 失败，不静默降级（Task 7 测试）。
4. 素材文件被清掉或损坏：引擎以 `READ_FAILED` 失败，不崩溃（Task 7 测试）。
5. 现有孤儿文件清理会把 `assets/` 里的素材当孤儿删掉；删相机时仍被处理中/失败作品引用的素材必须保留（Task 8 测试与 SQL 场景）。
6. 内置的四台相机不可删除；删除自定义相机后，历史作品的 `camera_profile_id` 必须置空（主键会被复用，不置空会让新相机继承旧作品）；轮盘上唯一的相机不能删（Task 12 测试与 SQL 场景）。

---

### Task 1: Robolectric 图形验证（先跑通再往下做）

**Files:**
- Modify: `gradle/libs.versions.toml`（`robolectric = "4.18.1"`，库 `robolectric = { module = "org.robolectric:robolectric", version.ref = "robolectric" }`）
- Modify: `core/image/build.gradle.kts`（`testImplementation(libs.robolectric)`；`android { testOptions { unitTests.isIncludeAndroidResources = true } }`）
- Test: `core/image/src/test/kotlin/com/luma/core/image/CanvasBlendSpikeTest.kt`

**Interfaces:** Produces: 之后所有 `Canvas` 测试沿用的注解组合 `@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35])`。

- [ ] **Step 1: 写测试 `screenBlendOfQuarterGrayOverHalfGrayIsAboutTwoFifthsBrighter`**：建 8×8 `ARGB_8888`，填 `0xFF808080`，用 `PorterDuffXfermode(PorterDuff.Mode.SCREEN)` 画 `0xFF404040`，断言中心像素红色分量在 160±2（screen = 1-(1-0.502)(1-0.251)）。
- [ ] **Step 2: 运行** `./gradlew :core:image:testDebugUnitTest --tests '*CanvasBlendSpikeTest*'`，期望先因依赖缺失失败，补上配置后 PASS（Robolectric 首次运行会把 android-all 下载进 Gradle 缓存，需要联网）。
- [ ] **Step 3: 若在 AGP 9 / JDK 17 下跑不通且找不到变通办法，停止整个计划并向用户报告**（设计文档第六节的退路是设备仪器测试或回到纯 Kotlin 像素运算，需要用户决定）。
- [ ] **Step 4: 提交** `build(test): add Robolectric native graphics for Canvas tests`

### Task 2: `:core:workflow` 工作流格式、校验与取景计划

**Files:**
- Modify: `settings.gradle.kts`（加入 `":core:workflow"`、`":core:creation"`）
- Create: `core/workflow/build.gradle.kts`（`luma.kotlin.library`；`api(project(":core:model"))`；`implementation(libs.kotlinx.serialization.json)`）
- Create（均在 `core/workflow/src/main/kotlin/com/luma/core/workflow/`）：`CameraWorkflow.kt`、`WorkflowValidator.kt`、`WorkflowConfig.kt`、`PreviewPlan.kt`、`WorkflowLimits.kt`
- Modify: `core/common/.../LumaError.kt`（+`WORKFLOW_INVALID`）、`core/ui/.../LocalizedText.kt` 与两份 `core/ui` strings（`error_workflow_invalid`）
- Test: `core/workflow/src/test/kotlin/com/luma/core/workflow/WorkflowValidatorTest.kt`、`WorkflowConfigTest.kt`、`PreviewPlanTest.kt`

**Interfaces:**
- Produces（`package com.luma.core.workflow`）：
  - `const val PHOTO = "photo"`；`enum class AssetFit { COVER, CONTAIN, STRETCH }`；`enum class BlendMode { NORMAL, SCREEN, ADD, MULTIPLY }`；`enum class Placement { CANVAS, SUBJECT }`
  - `@Serializable data class CameraWorkflow(val version: Int = 1, val nodes: List<WorkflowNode>, val output: String)`
  - `@Serializable sealed interface WorkflowNode { val id: String; val inputs: List<String> }`，子类型（`@SerialName` 即类型名）：`SubjectNode("subject", inputs=[PHOTO])`；`AssetNode("asset", assetId: Long, fit: AssetFit = COVER, inputs=[])`；`GlowNode("glow", inputs=[subjectId], color: Int 0xRRGGBB, radius: Float 0.005..0.15 占短边比例, strength: Float 0..1)`；`BlendNode("blend", inputs=[base, top], mode: BlendMode = NORMAL, opacity: Float 0..1 = 1, placement: Placement = CANVAS, anchorX: Float 0..1 = 0.5, anchorY: Float 0..1 = 0.5, scale: Float 0.05..4 = 1, rotationDeg: Float -180..180 = 0)`；`GradeNode("grade", inputs=[source], effect: EffectConfig)`
  - `object WorkflowLimits { const val MAX_NODES = 12; const val MAX_ASSETS_PER_CAMERA = 8 }`
  - `enum class WorkflowIssueCode { EMPTY, TOO_MANY_NODES, TOO_MANY_ASSETS, DUPLICATE_ID, UNKNOWN_INPUT, WRONG_INPUT_COUNT, WRONG_INPUT_TYPE, UNKNOWN_ASSET, PARAM_OUT_OF_RANGE, MISSING_OUTPUT }`；`data class WorkflowIssue(val code: WorkflowIssueCode, val nodeId: String?)`
  - `object WorkflowValidator { fun validate(workflow: CameraWorkflow, knownAssetIds: Set<Long>): List<WorkflowIssue>; fun requireValid(workflow: CameraWorkflow, knownAssetIds: Set<Long>) }`（后者有问题时 `fail(LumaError.WORKFLOW_INVALID)`）
  - `val WorkflowJson: Json`（`ignoreUnknownKeys = false`, `encodeDefaults = true`, `classDiscriminator = "type"`）；`fun CameraWorkflow.toConfigJson(): String`（输出 `{"workflow":{…}}`）；`fun parseWorkflow(configJson: String): CameraWorkflow?`（无 `workflow` 键、JSON 坏或含未知字段/类型都返回 null）
  - `data class PreviewOverlay(val assetId: Long, val anchorX: Float, val anchorY: Float, val scale: Float, val rotationDeg: Float, val opacity: Float)`；`data class PreviewPlan(val grade: EffectConfig, val overlays: List<PreviewOverlay>)`；`fun CameraWorkflow.previewPlan(): PreviewPlan`（`grade` = 列表里第一个 `GradeNode` 的 `effect`，没有则 `EffectConfig.Identity`；`overlays` = `placement == CANVAS` 且 `inputs[1]` 指向 `AssetNode` 的 `BlendNode`，按节点顺序）；`fun CameraProfile.previewPlan(): PreviewPlan?`（`parseWorkflow(configJson)?.previewPlan()`）
  - 全部校验规则按设计 5.3：id 唯一；`inputs` 只能引用 `PHOTO` 或更早的节点；`subject` 的输入必须是 `PHOTO`；各类型输入个数；`glow` 的输入必须是 `subject`；`assetId` 在 `knownAssetIds` 内；所有浮点参数在范围内且不是 NaN/Infinity；节点 ≤ 12；`AssetNode` 数 ≤ 8；`output` 必须是某个节点的 id。

- [ ] **Step 1: 写 `WorkflowValidatorTest`**，用名为 `sakuraPortrait()` 的辅助函数造合法工作流（subject→asset 背景→blend 人物压背景→asset 花瓣→blend screen 相对人物→grade）。用例：`validWorkflowHasNoIssues`；`duplicateIdIsRejected`；`forwardReferenceIsRejected`（引用后面的节点 → `UNKNOWN_INPUT`）；`unknownAssetIsRejected`；`missingOutputIsRejected`；`thirteenNodesAreRejected`（`TOO_MANY_NODES`）；`nineAssetNodesAreRejected`；`nanOpacityAndNegativeRadiusAreRejected`（`PARAM_OUT_OF_RANGE`）；`subjectMustTakePhoto`；`glowMustTakeASubject`；`blendNeedsTwoInputs`；`requireValidThrowsWorkflowInvalid`（捕获 `LumaException`，`error == LumaError.WORKFLOW_INVALID`）。
- [ ] **Step 2: 写 `WorkflowConfigTest`**：`roundTripKeepsEveryNode`；`parseReturnsNullForPlainEffectConfig`（输入 `{"preset":"vintage-film"}`）；`parseReturnsNullForUnknownNodeType`；`parseReturnsNullForUnknownKey`；`toConfigJsonWrapsUnderWorkflowKey`。
- [ ] **Step 3: 写 `PreviewPlanTest`**：`gradeComesFromFirstGradeNode`；`noGradeMeansIdentity`；`onlyCanvasPlacedAssetBlendsBecomeOverlays`；`subjectPlacedBlendsAreNotOverlays`。
- [ ] **Step 4: 运行** `./gradlew :core:workflow:test`，期望编译失败（类型未定义）。
- [ ] **Step 5: 按上面的 Interfaces 实现**（浮点范围检查要显式排除 NaN 与 ±Infinity；`WorkflowJson` 用 `SerializersModule`/`@Serializable sealed interface` 的默认多态即可）。
- [ ] **Step 6: 运行** `./gradlew :core:workflow:test :core:ui:assembleDebug`，期望全部 PASS。
- [ ] **Step 7: 提交** `feat(workflow): workflow format, validator and preview plan`

### Task 3: 提示词目录与渲染（`:core:creation`）

**Files:**
- Create: `core/creation/build.gradle.kts`（`luma.android.library`；namespace `com.luma.core.creation`；`api(project(":core:workflow"))`、`api(project(":core:model"))`、`api(project(":core:common"))`、`implementation(libs.kotlinx.serialization.json)`；`testImplementation(libs.robolectric)`；`testOptions.unitTests.isIncludeAndroidResources = true`）与 `src/main/AndroidManifest.xml`
- Create（`core/creation/src/main/kotlin/com/luma/core/creation/prompt/`）：`PromptSource.kt`、`AssetPromptSource.kt`、`PromptTemplate.kt`、`Prompts.kt`
- Create（`core/creation/src/main/assets/prompts/`）：`README.md`、`camera_architect/system.v1.md`、`camera_architect/tools/generate_asset.v1.md`、`camera_architect/tools/list_assets.v1.md`、`camera_architect/examples/sakura-portrait.json`、`asset_generation/background.v1.md`、`asset_generation/decoration.v1.md`、`asset_generation/glow_texture.v1.md`
- Test: `core/creation/src/test/kotlin/com/luma/core/creation/prompt/PromptTemplateTest.kt`、`PromptFilesTest.kt`；测试辅助 `FilePromptSource.kt`（读 `src/main/assets/prompts` 目录）

**Interfaces:**
- Produces: `interface PromptSource { fun read(path: String): String; fun list(dir: String): List<String> }`（路径相对 `prompts/`，`list` 返回直接子文件名）；`class AssetPromptSource(context: Context) : PromptSource`；`object PromptTemplate { fun render(template: String, values: Map<String, String>): String; fun placeholders(template: String): Set<String> }`（占位符 `{{name}}`；缺值抛 `IllegalArgumentException`；只在模板上单遍替换，值里的 `{{…}}` 原样保留；渲染后模板自带的占位符不得残留）；`class Prompts(private val source: PromptSource) { fun architectSystem(locale: String): String; fun toolDescription(toolName: String): String; fun assetPrompt(kind: AssetKind, style: String, description: String, aspect: String): String }`（`AssetKind` 在 Task 4 定义；本任务在 `core/model/src/main/kotlin/com/luma/core/model/camera/AssetKind.kt` 建 `@Serializable enum class AssetKind(val code: Int) { @SerialName("background") BACKGROUND(0), @SerialName("decoration") DECORATION(1), @SerialName("glow_texture") GLOW_TEXTURE(2); companion object { fun from(code: Int): AssetKind } }`，放在 `core:model` 是为了让 `CameraAsset` 与数据库层也能用）。
- 占位符集合：`system.v1.md` 用 `{{user_locale}}`、`{{max_nodes}}`、`{{max_assets}}`；素材模板用 `{{style}}`、`{{description}}`、`{{aspect}}`。`system.v1.md` 内容：角色（相机创意编排者）、工作流五种节点与取值范围（与 Task 2 一致）、"先调用 `generate_asset` 再给最终工作流"、需求含糊时先提问、"用 `{{user_locale}}` 回复用户"、输出约定为 `CameraWorkflow` JSON。`decoration.v1.md` 必须含透明背景要求，`glow_texture.v1.md` 必须含纯黑背景要求。`README.md` 写命名/占位符/版本约定（改语义时新增 `v2`，不原地改）。`examples/sakura-portrait.json` 为 `{ "request": "...", "assets": [{"assetId": 1, ...}], "workflow": <CameraWorkflow> }`。

- [ ] **Step 1: 写 `PromptTemplateTest`**：`replacesPlaceholders`；`missingValueThrows`；`userValueContainingBracesIsNotExpandedAgain`（值为 `"{{max_nodes}}"` 时输出保留字面量）；`placeholdersListsAllNames`。
- [ ] **Step 2: 写 `PromptFilesTest`**（用 `FilePromptSource`，无需 Robolectric）：`everyPromptFileUsesOnlyKnownPlaceholders`（扫描所有 `.md`，占位符 ⊆ 上述集合）；`architectSystemRendersWithoutLeftovers`；`assetPromptsRenderForEveryKind`；`decorationPromptMentionsTransparentAndGlowMentionsBlack`；`exampleWorkflowsPassTheValidator`（解析 `examples/*.json`，`WorkflowValidator.validate(workflow, 示例里 assets 的 id 集合)` 为空）。
- [ ] **Step 3: 运行** `./gradlew :core:creation:testDebugUnitTest`，期望编译失败。
- [ ] **Step 4: 实现上述类型与全部提示词文件**；`Prompts` 把 `max_nodes`/`max_assets` 取自 `WorkflowLimits`。
- [ ] **Step 5: 运行同一命令，期望 PASS。**
- [ ] **Step 6: 提交** `feat(creation): prompt directory, renderer and prompt tests`

### Task 4: 工具协议（Registry、Dispatcher、两个工具）

**Files:**
- Modify: `gradle/libs.versions.toml`（`kotlinxSchema = "0.6.0"`；库 `kotlinx-schema-generator-json = { module = "org.jetbrains.kotlinx:kotlinx-schema-generator-json", version.ref = "kotlinxSchema" }`）、`core/creation/build.gradle.kts`（`implementation(libs.kotlinx.schema.generator.json)`）
- Modify: `LumaError.kt`（+`UNKNOWN_TOOL`、`BAD_TOOL_ARGS`、`ASSET_FAILED`）、`LocalizedText.kt` 与两份 `core/ui` strings
- Create（`core/creation/src/main/kotlin/com/luma/core/creation/tools/`）：`AssetSpec.kt`、`AssetProcessingService.kt`、`AssetStore.kt`、`Tool.kt`、`ToolRegistry.kt`、`ToolDispatcher.kt`、`GenerateAssetTool.kt`、`ListAssetsTool.kt`
- Test: `core/creation/src/test/kotlin/com/luma/core/creation/tools/ToolDispatcherTest.kt`、`GenerateAssetToolTest.kt`、`ToolPromptsTest.kt`

**Interfaces:**
- Consumes: `Prompts`、`AssetKind`（Task 3）。
- Produces:
  - `@Serializable data class AssetSpec(val kind: AssetKind, val style: String, val description: String, val width: Int = 1024, val height: Int = 1024, val referenceAssetId: Long? = null)`（`width`/`height` 取值 64..1024，超出由工具返回 `BAD_TOOL_ARGS`）
  - `interface AssetProcessingService { val adapterKey: String; suspend fun generate(spec: AssetSpec, prompt: String): Bitmap }`
  - `data class GeneratedAsset(val id: Long, val kind: AssetKind, val width: Int, val height: Int, val description: String)`；`interface AssetStore { suspend fun save(bitmap: Bitmap, spec: AssetSpec, adapterKey: String, draftKey: String): GeneratedAsset; suspend fun list(draftKey: String): List<GeneratedAsset> }`
  - `data class ToolContext(val draftKey: String)`；`sealed interface ToolResult { data class Ok(val json: JsonObject) : ToolResult; data class Failed(val error: LumaError) : ToolResult }`
  - `interface Tool { val name: String; val description: String; val parametersSchema: JsonObject; suspend fun call(args: JsonObject, context: ToolContext): ToolResult }`
  - `class ToolRegistry(tools: List<Tool>) { fun definitions(): List<ToolDefinition>; fun find(name: String): Tool? }`，`data class ToolDefinition(val name: String, val description: String, val parametersSchema: JsonObject)`
  - `class ToolDispatcher(private val registry: ToolRegistry) { suspend fun dispatch(name: String, argsJson: String, context: ToolContext): ToolResult }`：未知工具 `Failed(UNKNOWN_TOOL)`；JSON 解析失败或缺字段 `Failed(BAD_TOOL_ARGS)`；工具内部抛 `LumaException` 返回其错误码，其他异常返回 `Failed(ASSET_FAILED)`。
  - `class GenerateAssetTool(prompts: Prompts, service: AssetProcessingService, store: AssetStore) : Tool`（`name = "generate_asset"`；`parametersSchema` 由 `SerializationClassJsonSchemaGenerator.Default.generateSchema(AssetSpec.serializer().descriptor)` 得到；成功返回 `{"assetId":…,"kind":"background","width":…,"height":…,"status":"ready"}`）；`class ListAssetsTool(store: AssetStore) : Tool`（`name = "list_assets"`，无参数，返回 `{"assets":[…]}`）。

- [ ] **Step 1: 写测试**（Bitmap 相关的类用 Task 1 的 Robolectric 注解；用内存假 `AssetStore`/假 `AssetProcessingService`）：`unknownToolFails`；`malformedJsonFails`；`missingRequiredFieldFails`；`oversizeAssetFails`；`generateAssetReturnsIdKindAndSize`；`serviceFailureBecomesAssetFailed`；`listAssetsReturnsDraftAssets`；`toolSchemaMarksKindStyleDescriptionRequired`；`ToolPromptsTest.everyRegisteredToolHasADescriptionFileAndViceVersa`（`prompts/camera_architect/tools/*.v1.md` 的文件名集合 == 注册表工具名集合）。
- [ ] **Step 2: 运行** `./gradlew :core:creation:testDebugUnitTest`，期望编译失败。
- [ ] **Step 3: 实现上述类型**；工具描述文本来自 `Prompts.toolDescription(name)`。
- [ ] **Step 4: 运行同一命令及 `:core:ui:assembleDebug`，期望 PASS。**
- [ ] **Step 5: 提交** `feat(creation): tool registry, dispatcher and asset tools`

### Task 5: 假素材适配器（Canvas）

**Files:**
- Create: `core/creation/src/main/kotlin/com/luma/core/creation/assets/ProceduralAssetService.kt`
- Test: `core/creation/src/test/kotlin/com/luma/core/creation/assets/ProceduralAssetServiceTest.kt`

**Interfaces:** Consumes `AssetProcessingService`、`AssetSpec`、`AssetKind`。Produces `class ProceduralAssetService : AssetProcessingService`（`adapterKey = "procedural"`）。
行为：风格词包含 `sakura`/`neon`/`energy`/`film` 之一选对应调色板，否则用 `pastel`；`BACKGROUND` 为不透明渐变加光斑；`DECORATION` 为透明底上的樱花花瓣（`sakura`）或火花/星点（其他风格）；`GLOW_TEXTURE` 为纯黑不透明底上的柔和径向光。`Random` 种子取 `spec.hashCode()`，同一 `spec` 结果逐像素相同。

- [ ] **Step 1: 写测试**（Robolectric `NATIVE`）：`sizeMatchesSpec`；`sameSpecGivesIdenticalPixels`；`differentStyleGivesDifferentPixels`；`backgroundIsFullyOpaque`；`decorationHasTransparentAndOpaquePixels`；`glowTextureCornerIsOpaqueBlackAndCenterIsBrighter`。
- [ ] **Step 2: 运行** `./gradlew :core:creation:testDebugUnitTest --tests '*ProceduralAssetServiceTest*'`，期望编译失败。
- [ ] **Step 3: 实现** `ProceduralAssetService`（`withContext(Dispatchers.Default)`；用 `Canvas`/`Path`/`RadialGradient`/`LinearGradient`）。
- [ ] **Step 4: 运行同一命令，期望 PASS。**
- [ ] **Step 5: 提交** `feat(creation): procedural mock asset adapter`

### Task 6: 编排者接口与假 AI（`ScriptedArchitect`）

**Files:**
- Create（`core/creation/src/main/kotlin/com/luma/core/creation/architect/`）：`CreationText.kt`、`CreationEvent.kt`、`CreationRequest.kt`、`CameraDesign.kt`、`CameraArchitect.kt`、`Recipe.kt`、`RecipeBook.kt`、`ScriptedArchitect.kt`
- Create（`core/creation/src/main/assets/prompts/recipes/`）：`anime-sakura.json`、`cyber-neon.json`、`energy-blue.json`、`retro-film.json`、`fallback.json`
- Test: `core/creation/src/test/kotlin/com/luma/core/creation/architect/ScriptedArchitectTest.kt`、`RecipeFilesTest.kt`

**Interfaces:**
- Consumes: `ToolDispatcher`、`ToolContext`、`ToolResult`、`AssetSpec`、`CameraWorkflow`、`WorkflowValidator`、`PromptSource`。
- Produces:
  - `sealed interface CreationText { data class Key(val key: String, val args: List<String> = emptyList()) : CreationText; data class Literal(val text: String) : CreationText }`
  - `data class CreationRequest(val text: String, val locale: String, val referenceImagePath: String? = null, val answers: List<String> = emptyList())`；`data class CameraDesign(val name: String, val description: String, val workflow: CameraWorkflow)`
  - `sealed interface CreationEvent { Thinking(text: CreationText); ToolCalled(callId: String, tool: String, argsJson: String); ToolFinished(callId: String, tool: String, result: ToolResult); Question(text: CreationText, choices: List<CreationText>); Final(design: CameraDesign); Failed(error: LumaError) }`
  - `interface CameraArchitect { fun design(request: CreationRequest, dispatcher: ToolDispatcher, context: ToolContext): Flow<CreationEvent> }`
  - `@Serializable data class Recipe(val id: String, val keywords: List<String>, val name: String, val description: String, val assets: List<AssetSpec>, val workflow: CameraWorkflow)`（配方里 `AssetNode.assetId` 存的是 `assets` 的 **0 起下标**，`ScriptedArchitect` 在拿到真实素材 id 后重映射）；`class RecipeBook(val recipes: List<Recipe>) { companion object { fun load(source: PromptSource): RecipeBook }; fun match(text: String): Recipe? }`（关键词大小写不敏感；命中词最多者胜；无命中返回 `null`；`fallback` 不参与匹配）。
  - `class ScriptedArchitect(private val book: RecipeBook, private val fallback: Recipe) : CameraArchitect`。行为：合并 `text` 与 `answers` 后若去空白长度 < 4 且无 `answers` → 只发一个 `Question`（`CreationText.Key("creation.question.style")`，四个风格 `Key` 选项）后结束；否则依次发 `Thinking("creation.thinking.understand")`、对每个素材规格 `ToolCalled`→`dispatcher.dispatch("generate_asset", …)`→`ToolFinished`、`Thinking("creation.thinking.compose")`，用返回的 `assetId` 重映射工作流并 `WorkflowValidator.requireValid`，最后 `Final`；任何工具返回 `Failed` 则发 `Failed(error)` 并结束；无匹配用 `fallback`。
- 配方内容：`anime-sakura`（关键词 `樱花`、`动漫`、`日系`、`sakura`、`anime`；背景 + 花瓣 + 粉色光晕 + 暖色 `grade`）；`cyber-neon`（`赛博`、`霓虹`、`未来`、`cyber`、`neon`；深色背景 + 霓虹光晕 + 冷色 `grade`）；`energy-blue`（`能量`、`蓝色`、`特效`、`energy`；蓝色 `glow` + 光斑 `screen`）；`retro-film`（`复古`、`胶片`、`film`、`retro`；仅 `grade` 加暗角颗粒）；`fallback`（柔和渐变背景 + 轻微 `grade`）。

- [ ] **Step 1: 写测试**（假 `Tool`：`generate_asset` 依次返回 id 101、102…；`ScriptedArchitectTest`）：`chineseSakuraRequestPicksAnimeSakura`（断言 `Final.design.name` 与工具调用次数等于配方素材数）；`cyberAndEnergyKeywordsPickTheirRecipes`；`unmatchedLongTextUsesFallback`；`shortTextAsksOneQuestionAndStops`；`answerAfterQuestionProducesFinal`；`eventsComeInTheDocumentedOrder`；`finalWorkflowPassesValidatorWithToolReturnedIds`；`toolFailureEmitsFailedAndNoFinal`；`whitespaceOnlyTextAsksAQuestion`。`RecipeFilesTest.everyRecipeFileParsesAndValidatesWithFakeIds`（每个配方文件解析成功、素材数 ≤ 8，用 `1..n` 重映射后通过校验器）。
- [ ] **Step 2: 运行** `./gradlew :core:creation:testDebugUnitTest --tests '*architect*'`，期望编译失败。
- [ ] **Step 3: 实现全部类型与五个配方文件**。
- [ ] **Step 4: 运行同一命令，期望 PASS。**
- [ ] **Step 5: 提交** `feat(creation): architect interface and scripted mock AI with recipes`

### Task 7: `WorkflowEngine`（`:core:image`）

**Files:**
- Modify: `core/image/build.gradle.kts`（`api(project(":core:workflow"))`）、`core/image/.../PortraitCutout.kt`（抽出 `fun matte(src: Bitmap): Bitmap` 返回同尺寸 `ARGB_8888`，alpha 即人物蒙版，没有人物时 `fail(LumaError.NO_PERSON)`；`cut` 改为复用它，行为不变）
- Create（`core/image/src/main/kotlin/com/luma/core/image/workflow/`）：`SubjectSegmenter.kt`、`AssetBitmaps.kt`、`MlKitSubjectSegmenter.kt`、`WorkflowEngine.kt`
- Test: `core/image/src/test/kotlin/com/luma/core/image/workflow/WorkflowEngineTest.kt`

**Interfaces:**
- Consumes: `CameraWorkflow` 及各节点、`EffectRenderer.apply`。
- Produces: `fun interface SubjectSegmenter { fun matte(photo: Bitmap): Bitmap }`；`fun interface AssetBitmaps { fun load(assetId: Long, maxSide: Int): Bitmap }`（文件缺失/损坏时抛 `LumaException(READ_FAILED)`）；`object MlKitSubjectSegmenter : SubjectSegmenter`（调用 `PortraitCutout.matte`）；`class WorkflowEngine(private val segmenter: SubjectSegmenter, private val assets: AssetBitmaps) { fun render(photo: Bitmap, workflow: CameraWorkflow): Bitmap }`。
- 语义（测试按此断言）：所有图层与输入照片同尺寸 `ARGB_8888`；`subject` = 照片按蒙版 alpha 抠出，并记录蒙版外框（alpha > 127 的像素包围盒）；`asset` 按 `fit` 缩放到画面（`COVER` 居中裁切、`CONTAIN` 居中留透明、`STRETCH` 拉伸）；`glow` = 人物蒙版按 `radius × 短边` 模糊后染成 `color`，alpha 乘 `strength`；`blend` 把顶层按 `scale`（相对画面）缩放、`rotationDeg` 旋转后，以锚点为中心放到底层副本上，`placement == CANVAS` 锚点取画面比例，`SUBJECT` 取第一个 `subject` 节点外框的比例，混合模式对应 `PorterDuff.Mode.SRC_OVER/SCREEN/ADD/MULTIPLY`，`opacity` 作 paint alpha；`grade` 用 `EffectRenderer.apply`；最终 `output` 图层铺在黑底上返回不透明位图；节点用 `SubjectNode` 时分割结果为空则 `NO_PERSON` 异常原样抛出。

- [ ] **Step 1: 写测试**（Robolectric `NATIVE`；40×40 照片，蓝色底、中间 20×20 红块；假分割器返回中间方块蒙版；背景素材纯绿）：`backgroundReplacementKeepsSubjectInsideAndShowsAssetOutside`（人物内像素为红、外为绿）；`screenGlowBrightensJustOutsideTheSubject`；`decorationAnchoredToSubjectLandsOnTheSubjectCorner`（`placement = SUBJECT`、锚点 (1,0)，该角附近像素变为素材色，画面另一角不变）；`containFitLeavesTransparentBars`；`gradeDesaturates`（`saturation = 0` 后输出中 R≈G≈B）；`noPersonThrowsNoPerson`（分割器抛 `NO_PERSON`）；`missingAssetThrowsReadFailed`（`AssetBitmaps` 抛 `READ_FAILED`）；`outputIsOpaqueAndSameSize`。
- [ ] **Step 2: 运行** `./gradlew :core:image:testDebugUnitTest --tests '*WorkflowEngineTest*'`，期望编译失败。
- [ ] **Step 3: 实现** `PortraitCutout.matte` 与上面的类型；模糊用 `BlurMaskFilter` 或降采样再放大，由实现者选；确保现有抠图相机行为不变（`cut` 的输出与之前一致）。
- [ ] **Step 4: 运行同一命令及 `./gradlew :core:image:testDebugUnitTest`，期望 PASS。**
- [ ] **Step 5: 提交** `feat(image): workflow engine compositing with Canvas`

### Task 8: 数据库 v6、素材管理与清理

**Files:**
- Modify: `docs/database/schema.sql`（新表 `camera_asset`，`PRAGMA user_version = 6`）、`core/database/.../migration/Migrations.kt`（`CURRENT_VERSION = 6L`，加 `5L to listOf(...)`）、`docs/database/verify_migrations.py`（`CURRENT = 6`，新增检查）、`docs/database/database-design.md`、`core/storage/.../LumaFileStore.kt`（`StoreDir.ASSETS("assets")`，并计入 `storedFiles`）
- Create: `core/model/src/main/kotlin/com/luma/core/model/camera/CameraAsset.kt`；`core/database/src/main/kotlin/com/luma/core/database/dao/CameraAssetDao.kt`、`mapper/CameraAssetMapper.kt`；`core/data/src/main/kotlin/com/luma/core/data/repository/AssetManager.kt`、`OrphanFiles.kt`
- Modify: `core/data/build.gradle.kts`（`api(project(":core:creation"))`）、`MediaRepository.kt`（`cleanOrphanFiles` 接受额外已知路径）
- Test: `core/data/src/test/kotlin/com/luma/core/data/repository/OrphanFilesTest.kt`；扩展 `verify_migrations.py`

**Interfaces:**
- Produces: 表 `camera_asset(camera_asset_id INTEGER PRIMARY KEY, camera_profile_id INTEGER, draft_key TEXT, asset_kind INTEGER NOT NULL CHECK (asset_kind IN (0,1,2)), storage_path TEXT NOT NULL UNIQUE, width INTEGER NOT NULL, height INTEGER NOT NULL, description TEXT NOT NULL, adapter_key TEXT NOT NULL, created_at INTEGER NOT NULL DEFAULT (...))`（`STRICT`，沿用现有时间戳默认表达式与注释风格）；索引 `idx_camera_asset_camera(camera_profile_id)`、`idx_camera_asset_draft(draft_key)`。
  - `data class CameraAsset(val id: Long, val cameraProfileId: Long?, val draftKey: String?, val kind: AssetKind, val storagePath: String, val width: Int, val height: Int, val description: String, val adapterKey: String, val createdAt: Long)`（`AssetKind` 来自 Task 3 的 `core:model`）
  - `CameraAssetDao`：`insert(draftKey, kind, path, w, h, description, adapterKey): Long`、`get(id)`、`listForDraft(draftKey)`、`listForCamera(cameraId)`、`attachDraft(draftKey, cameraId): Int`、`detachCamera(cameraId): Int`（把 `camera_profile_id` 与 `draft_key` 置空）、`knownPaths(): Set<String>`、`deleteUnused(cutoffMs: Long): List<String>`（返回被删行的路径；见规则）。
  - `class AssetManager(dao: CameraAssetDao, store: LumaFileStore) : AssetStore, AssetBitmaps`，另有 `suspend fun cleanUnused(now: Long = System.currentTimeMillis())`、`fun file(assetId: Long): File?`。
  - `object OrphanFiles { fun select(stored: List<String>, knownMedia: Set<String>, knownAssets: Set<String>): List<String> }`；`MediaRepository.cleanOrphanFiles(extraKnown: Set<String> = emptySet())`。
- 规则（`deleteUnused`）：删除 `camera_profile_id IS NULL` 且（`draft_key IS NULL` 或 `created_at < cutoff`，cutoff = 现在 − 24 小时）且**没有**任何 `status IN (processing, failed)` 的 `creative_work` 的 `camera_config_snapshot_json` 通过 `json_tree` 里 `key = 'assetId' AND value = camera_asset_id` 引用它的行，并删除对应文件。

- [ ] **Step 1: 写 `OrphanFilesTest`**：`assetFilesAreNotOrphans`（`stored = [assets/a.png, outputs/x.jpg]`，`knownAssets = {assets/a.png}` → 只返回 `outputs/x.jpg`）；`unknownFilesAreOrphans`。
- [ ] **Step 2: 在 `verify_migrations.py` 加场景**：v5→v6 迁移后新旧库列一致、`asset_kind` CHECK 生效、`storage_path` 唯一；`deleteUnused` 的真实 SQL（从 `CameraAssetDao.kt` 用正则取出，沿用该脚本现有做法）在数据上给出预期结果：被处理中作品引用的游离素材保留、被已完成作品引用的删除、新草稿保留、超过 24 小时的草稿素材删除、已挂到相机的素材保留。
- [ ] **Step 3: 运行** `python docs/database/verify_migrations.py`，期望新场景 FAIL（表不存在）。
- [ ] **Step 4: 实现** schema、迁移、DAO、`AssetManager`（`save` 用 `BitmapLoader.savePng` 写入 `StoreDir.ASSETS`；`load(assetId, maxSide)` 用 `BitmapLoader.load`，行或文件缺失抛 `LumaException(READ_FAILED)`）、`OrphanFiles`，并让 `cleanOrphanFiles` 使用它。更新 `database-design.md`（新表、v5→v6 说明、清理规则）。
- [ ] **Step 5: 运行** `sqlite3 :memory: < docs/database/schema.sql && python docs/database/verify_migrations.py && ./gradlew :core:data:testDebugUnitTest :core:database:assembleDebug`，期望全部 PASS。
- [ ] **Step 6: 提交** `feat(db): camera_asset table, asset manager and orphan-safe cleanup (schema v6)`

### Task 9: 保存相机与拍后合成（`:core:data`）

**Files:**
- Create: `core/data/src/main/kotlin/com/luma/core/data/repository/CameraCreationRepository.kt`、`core/data/src/main/kotlin/com/luma/core/data/creation/CameraCreation.kt`、`core/creation/src/main/kotlin/com/luma/core/creation/sample/SamplePortrait.kt`
- Modify: `CameraProfileDao.kt`（`getByKey(key)`）、`WorkRepository.kt`（`startCreation` 加工作流分支）、`WorkProcessor.kt`（构造函数加 `engine: WorkflowEngine`；`AI_STILL` 按快照分流）、`core/model/.../RecreateRules.kt`、`core/data/.../di/LumaGraph.kt`、`app/.../LumaApplication.kt`
- Test: `core/model/src/test/.../RecreateRulesTest.kt`（扩展）、`core/data/src/test/kotlin/com/luma/core/data/repository/CameraCreationRulesTest.kt`

**Interfaces:**
- Consumes: Task 2/4/6/7/8 的全部类型。
- Produces:
  - `RecreateRules.canRecreate`：新增分支 `camera.isUserCreated && camera.kind == CameraKind.AI -> source == MediaKind.IMAGE`（放在 `CUTOUT` 之前）。
  - `object CameraCreationRules { fun validateForSave(name: String, design: CameraDesign, draftAssetIds: Set<Long>, customCount: Int) }`（纯函数，位于 `core/data/.../repository/`：名称空/过长 → `NAME_EMPTY`/`NAME_TOO_LONG`；自定义相机已达上限 → `CAMERA_LIMIT`；工作流用 `WorkflowValidator.requireValid`）。
  - `class CameraCreationRepository(cameraDao: CameraProfileDao, assetDao: CameraAssetDao)`：`suspend fun save(name: String, design: CameraDesign, userText: String, draftKey: String): LumaResult<Long>`——`profile_origin = 1`，`kind = CameraKind.AI`，`base_camera_profile_id` = `native` 相机，`config_json = design.workflow.toConfigJson()`，`prompt = userText.take(Limits.PROMPT_MAX)`，随后 `assetDao.attachDraft(draftKey, newId)`；附着失败则 `cameraDao.deleteCustom(newId)` 并返回错误。
  - `WorkRepository.startCreation`：`parseWorkflow(camera.configJson) != null` 时 `enqueue(WorkKind.AI_STILL, setId, camera, CutoutParams(source.id) 的 JSON, listOf(source.id))`（放在 `CUTOUT` 分支前）。`WorkProcessor`：`AI_STILL` 时若 `parseWorkflow(a.w.work.cameraConfigSnapshotJson) != null` 走新方法 `workflowStill(a)`（`still(source, 2048)` → `engine.render` → `saveJpeg(a, bmp, "wf_")`），否则走原 `cutout(a)`。
  - `class SamplePortrait(width: Int, height: Int) { val photo: Bitmap; val matte: Bitmap }`（用 `Canvas` 画天空渐变背景加头部椭圆和肩部剪影；`matte` 的 alpha 在剪影处为 255，其余为 0）。
  - `class CameraCreation(architect: CameraArchitect, registry: ToolRegistry, assets: AssetManager, repository: CameraCreationRepository, engineFactory: (SubjectSegmenter) -> WorkflowEngine, mediaRepository: MediaRepository)`：`fun newDraftKey(): String`；`fun design(request: CreationRequest, draftKey: String): Flow<CreationEvent>`；`suspend fun trial(design: CameraDesign): LumaResult<Bitmap>`（最近一张原图存在则用真实分割器，否则用 `SamplePortrait` 的 `photo` 与固定蒙版分割器；返回 ≤ 1080 的位图）；`suspend fun save(name: String, design: CameraDesign, userText: String, draftKey: String): LumaResult<Long>`。
  - `LumaGraph` 增加 `val creation: CameraCreation` 与 `val assets: AssetManager`；`LumaApplication` 装配：假素材适配器 `ProceduralAssetService()`、`ScriptedArchitect(RecipeBook.load(AssetPromptSource(this)), 其中的 fallback)`、`ToolRegistry(listOf(GenerateAssetTool(...), ListAssetsTool(...)))`、`WorkProcessor(..., WorkflowEngine(MlKitSubjectSegmenter, assets))`；启动清理里在 `cleanOrphanFiles` 之前加 `runCatching { assets.cleanUnused() }`，并把 `assetDao.knownPaths()` 传给 `cleanOrphanFiles`。

- [ ] **Step 1: 写测试**：`RecreateRulesTest` 新增 `customAiCameraAcceptsImagesOnly`（图片 true，视频 false，GIF false）、`builtInCutoutStillWorks`；`CameraCreationRulesTest`：`emptyNameRejected`、`nameOverEighteenRejected`、`limitReachedRejected`、`invalidWorkflowRejected`、`validDesignPasses`。
- [ ] **Step 2: 运行** `./gradlew :core:model:test :core:data:testDebugUnitTest`，期望编译失败或新用例 FAIL。
- [ ] **Step 3: 实现**上述全部；`SamplePortrait` 用固定种子不依赖随机。
- [ ] **Step 4: 运行** `./gradlew assembleDebug testDebugUnitTest`，期望 PASS。
- [ ] **Step 5: 提交** `feat(data): save workflow cameras and render them after capture`

### Task 10: 取景运行时

**Files:**
- Modify: `feature/camera/build.gradle.kts`（`implementation(project(":core:workflow"))`）、`feature/camera/.../CameraScreen.kt`、`feature/camera/.../CameraOverlays.kt`

**Interfaces:** Consumes `CameraProfile.previewPlan()`、`PreviewOverlay`、`LumaGraph.assets.file(assetId)`。
- [ ] **Step 1: 改取景调色**：`CameraScreen.kt` 里计算 `config` 的那一行改为：`EFFECT` 相机仍用 `EffectConfig.parse(configJson)`，否则用 `camera.previewPlan()?.grade`（现有 `ColorMatrixColorFilter` 管线不变）。
- [ ] **Step 2: 加叠加层**：在 `CameraOverlays.kt` 新增 `@Composable internal fun WorkflowOverlays(overlays: List<PreviewOverlay>, file: (Long) -> File?, modifier: Modifier)`，在取景框 `frameModifier` 区域上方按 `anchorX/anchorY/scale/rotationDeg/opacity` 画素材（`LocalMedia` 或 Coil `AsyncImage`），仅当 `preferences` 与相机类型允许时显示，不拦截触摸。
- [ ] **Step 3: 构建并在测试机上验证**：`./gradlew installDebug`；在 Task 11 之后用已保存的相机检查（本任务没有自动化测试，取景计划本身已由 Task 2 的 `PreviewPlanTest` 覆盖）。
- [ ] **Step 4: 提交** `feat(camera): show workflow grade and canvas overlays in the viewfinder`

### Task 11: 对话式创建界面

**Files:**
- Create（`feature/camera/src/main/kotlin/com/luma/feature/camera/create/`）：`CreateReducer.kt`、`CreateCameraViewModel.kt`、`CreateCameraChatScreen.kt`
- Modify: `feature/camera/src/main/res/values{,-zh}/strings.xml`（`creation_*` 文案及 `CreationText.Key` 的全部键）、`app/.../LumaNavHost.kt`（`CREATE_CAMERA` 指向新页面，新增 `create-camera-manual` 指向现有 `CreateCameraScreen`）
- Test: `feature/camera/src/test/kotlin/com/luma/feature/camera/create/CreateReducerTest.kt`

**Interfaces:**
- Consumes: `CreationEvent`、`CreationText`、`CameraDesign`、`CameraCreation`。
- Produces: `sealed interface ChatItem { User(text: String); Status(text: CreationText); Tool(callId: String, tool: String, assetId: Long?, state: Running|Done|Failed); Question(text: CreationText, choices: List<CreationText>); Error(error: LumaError) }`；`enum class Stage { IDLE, WORKING, QUESTION, PREVIEW, SAVED }`；`data class CreateState(val items: List<ChatItem> = emptyList(), val stage: Stage = IDLE, val design: CameraDesign? = null)`；`object CreateReducer { fun onSend(state: CreateState, text: String): CreateState; fun onEvent(state: CreateState, event: CreationEvent): CreateState; fun onSaved(state: CreateState): CreateState }`。
- 行为：`onSend` 追加 `User` 并进入 `WORKING`；`Thinking` → `Status`；`ToolCalled` → `Tool(Running)`；`ToolFinished` → 把同 `callId` 更新为 `Done`（带 `assetId`）或 `Failed`；`Question` → `Question` 且 `stage = QUESTION`；`Final` → 保存 `design` 且 `stage = PREVIEW`；`Failed` → `Error` 且 `stage = IDLE`。
- 界面：顶栏显示"演示模式"标识；输入框加参考图选择（`PickVisualMedia`，用 `LumaFileStore.importUri(uri, StoreDir.TEMP)` 复制进私有存储，只把路径放进 `CreationRequest.referenceImagePath`）；消息列表（素材缩略图来自 `assets.file(assetId)`）；提问用快捷回复按钮；`PREVIEW` 阶段显示 `creation.trial(design)` 的试拍图、可编辑名称（≤ `Limits.CAMERA_NAME_MAX`）与"保存"；页面底部是"手动创建（仅调色）"入口。

- [ ] **Step 1: 写 `CreateReducerTest`**：`sendAppendsUserAndStartsWorking`；`toolEventsUpdateTheSameItemByCallId`；`failedToolMarksItemFailed`；`questionSwitchesStageToQuestion`；`finalKeepsDesignAndEntersPreview`；`failedEventShowsErrorAndReturnsToIdle`。
- [ ] **Step 2: 运行** `./gradlew :feature:camera:testDebugUnitTest`，期望编译失败。
- [ ] **Step 3: 实现** `CreateReducer`（纯函数）、ViewModel（把 `CameraCreation.design(...)` 的事件流接到 `CreateReducer.onEvent`，试拍、保存、保存成功后返回）与界面；补齐中英文文案，`CreationText.Key` 的每个键都要有字符串。
- [ ] **Step 4: 运行** `./gradlew assembleDebug testDebugUnitTest`，期望 PASS。
- [ ] **Step 5: 提交** `feat(camera): conversational custom camera creation with the scripted architect`

### Task 12: 删除自定义相机（内置相机锁定）

**Files:**
- Modify: `core/common/.../LumaError.kt`（+`CAMERA_BUILT_IN`）、`core/ui/.../LocalizedText.kt` 与两份 `core/ui` strings（`error_camera_built_in`）
- Create: `core/model/src/main/kotlin/com/luma/core/model/camera/CameraDeletion.kt`；`core/database/src/main/kotlin/com/luma/core/database/dao/CameraDeleteSql.kt`
- Modify: `core/database/.../dao/CameraProfileDao.kt`（重写 `deleteCustom`）、`core/data/.../repository/CameraRepository.kt`（`deleteCustom` 返回 `LumaResult<Unit>`）、`feature/camera/.../CamerasViewModel.kt`、`feature/camera/.../CamerasScreen.kt`、`feature/camera/src/main/res/values{,-zh}/strings.xml`、`docs/database/verify_migrations.py`、`docs/database/database-design.md`
- Test: `core/model/src/test/kotlin/com/luma/core/model/camera/CameraDeletionTest.kt`；扩展 `verify_migrations.py`

**Interfaces:**
- Consumes: `CameraProfile`、`LumaError`、Task 8 的 `camera_asset` 表。
- Produces:
  - `object CameraDeletion { fun check(camera: CameraProfile, otherAppliedUnlockedCount: Int): LumaError? }`：`!camera.isUserCreated` → `CAMERA_BUILT_IN`；`camera.isEnabled && camera.isUnlocked && otherAppliedUnlockedCount == 0` → `CAMERA_LAST_APPLIED`；其余 `null`。
  - `internal object CameraDeleteSql { const val UNLINK_WORKS = "UPDATE creative_work SET camera_profile_id = NULL WHERE camera_profile_id = ?"; const val DETACH_ASSETS = "UPDATE camera_asset SET camera_profile_id = NULL, draft_key = NULL WHERE camera_profile_id = ?"; const val DELETE_CUSTOM = "DELETE FROM camera_profile WHERE camera_profile_id = ? AND profile_origin = 1" }`
  - `CameraProfileDao.deleteCustom(id: Long)`：在一个写事务里读出该相机，用 `CameraDeletion.check`（`otherAppliedUnlockedCount` 用 SQL 统计其余已应用且已解锁的相机）有错误则 `fail(error)`，否则依次执行上面三条 SQL；相机不存在则什么也不做。
  - `CameraRepository.deleteCustom(profile: CameraProfile): LumaResult<Unit>`（`runLuma`）；`CamerasViewModel.delete(camera, onFailure)`。
- 界面：「相机」标签页里，只有 `camera.isUserCreated` 的卡片显示一个小的删除图标按钮（内置相机不显示，没有任何删除入口）；点击弹出确认对话框（标题含相机名；正文说明"已拍的作品会保留"；确认/取消），确认后调用 `delete`，失败用 `localizedText()` 弹 toast。删除后轮盘与列表随数据库观察自动更新；`CameraViewModel` 已有的按 id 保持选中逻辑负责选中项回退。

- [ ] **Step 1: 写 `CameraDeletionTest`**：`builtInCamerasAreLocked`（对 `native`、`cutout`、`nine-grid`、`gif` 四个 key 的 `isUserCreated = false` 相机均返回 `CAMERA_BUILT_IN`）；`onlyAppliedCameraCannotBeDeleted`；`appliedCameraWithOthersCanBeDeleted`；`hiddenCameraCanBeDeletedEvenWhenAlone`；`lockedCameraCanBeDeleted`。
- [ ] **Step 2: 在 `verify_migrations.py` 加场景**（沿用从源码正则取 SQL 的做法，取 `CameraDeleteSql` 的三个常量）：造一台自定义相机、两条引用它的作品和一条挂在它名下的素材；依次执行三条 SQL 后：作品的 `camera_profile_id` 为 NULL；素材 `camera_profile_id` 与 `draft_key` 为 NULL；相机行不存在；再插入一台新相机（拿到被复用的主键）后，旧作品仍不指向它；对内置相机 id 执行 `DELETE_CUSTOM` 影响 0 行。
- [ ] **Step 3: 运行** `./gradlew :core:model:test` 与 `python docs/database/verify_migrations.py`，期望新用例/场景 FAIL。
- [ ] **Step 4: 实现**上述类型、DAO、仓库、界面与中英文文案；更新 `database-design.md` 的删除规则一节。
- [ ] **Step 5: 运行** `./gradlew assembleDebug testDebugUnitTest && python docs/database/verify_migrations.py`，期望全部 PASS。
- [ ] **Step 6: 提交** `feat(camera): delete custom cameras while built-in cameras stay locked`

### Task 13: 文档、整体验证与设备冒烟

**Files:** Modify `README.md`（相机管理/创建描述、模块表加 `core/workflow`、`core/creation`）、`AGENTS.md`（模块与提示词目录一句说明）、`docs/superpowers/specs/2026-11-30-ai-custom-camera-design.md`（如与实现有出入，据实更新）。

- [ ] **Step 1: 全量检查**：`./gradlew assembleDebug testDebugUnitTest && sqlite3 :memory: < docs/database/schema.sql && python docs/database/verify_migrations.py`，期望全部 PASS。
- [ ] **Step 2: 设备冒烟（连接的测试机，保持屏幕常亮）**：`./gradlew installDebug`；①在轮盘滑到"新建"，输入"日系动漫樱花相机"，看到工具进度与素材缩略图，试拍预览出现，改名并保存；②新相机出现在轮盘与「相机」标签页；③取景时看到调色与叠加层；④拍一张有人物的照，几秒内照片集里出现成片，原图不变；⑤对着无人物场景拍一张，作品失败并提示没找到人物；⑥输入过短文字，得到一次提问；⑦"手动创建（仅调色）"入口可用，旧流程不受影响；⑧内置四台相机的卡片上没有删除入口，自建相机可删除：确认后它从列表和轮盘消失，已拍的作品仍在照片集里，原来选中它的取景页回到相邻相机。
- [ ] **Step 3: 更新文档**并提交 `docs: describe the AI custom camera pipeline and prompt directory`。
