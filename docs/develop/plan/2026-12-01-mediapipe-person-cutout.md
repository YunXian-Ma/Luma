# MediaPipe 人像分割迁移实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans or superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**目标：** 使用用户选定的 MediaPipe SelfieMulticlass 替换 ML Kit 人像分割，保持离线处理、输出尺寸和错误行为，并改善抠图边缘。

**架构：** 在 `core:image` 增加实现 `SubjectSegmenter` 的 MediaPipe 适配器，使用本地打包的 `selfie_multiclass_256x256.tflite` 和 `ImageSegmenter` confidence masks。按用户决定移除 ML Kit 回退，并将内置抠图相机和贴图工作流统一迁移到 MediaPipe。

**技术栈：** Kotlin、Android、MediaPipe Tasks Vision `1.2.3`、打包的 SelfieMulticlass `.tflite` 模型、JUnit/Robolectric。

**Spec：** [MediaPipe 人像分割设计](./2026-12-01-mediapipe-person-cutout-design.md)

## 全局约束

- 当前 `minSdk = 26`；Google Tasks Vision `1.2.3` AAR Manifest 声明 `minSdkVersion = 24`，官方设置指南则写 API 28。保留现有 26，并验证实际 Manifest 合并；不提高最低版本。
- 人像模型必须随应用打包并离线运行；不添加运行时模型下载或网络请求。
- `SubjectSegmenter.matte(photo)` 必须返回与输入等尺寸的蒙版；无可用人物时抛出 `LumaException(NO_PERSON)`。
- 贴图工作流不得缩小来源位图；成片尺寸必须与实际送入工作流的来源位图一致。
- 不覆盖原始照片；不把模型推理加入实时取景器。
- 用户已选定并测试 SelfieMulticlass、要求删除 ML Kit 回退，并确认共享两条分割路径；模型和作用范围不再待定。
- 测试机将断开；不执行实体设备测试。以单元测试、Gradle 构建和 Manifest 检查验证；不把实体测试作为本任务完成门槛。

## Review Focus

- SelfieMulticlass 的类别 0 是背景，其他类别是人物组成部分；人物置信度映射错误会产生反向/缺失蒙版，覆盖 Task 3 测试。
- 全零或低置信度蒙版不能被保存为成功成片；覆盖 Task 3 测试。
- EXIF 旋转与非 `ARGB_8888` 来源不能造成蒙版错位；覆盖 Task 3 测试。
- 并发 WorkManager 任务不能并发访问非线程安全的 `ImageSegmenter` 实例；覆盖 Task 4 测试。
- API 26/27 不能因 MediaPipe 依赖而静默失去支持；在 Task 1 解决最低版本门槛。

---

### Task 1：添加 MediaPipe Tasks 依赖并验证 SDK 合并

**文件：**
- 修改：`gradle/libs.versions.toml`
- 修改：`core/image/build.gradle.kts`

- **输入：** 已选模型 SelfieMulticlass、`tasks-vision = 1.2.3`、保留 `minSdk = 26`。
- **产出：** `:core:image` 直接依赖固定版本的 MediaPipe Tasks Vision。

- [x] **Step 1：添加版本目录项和模块依赖**

- [x] **Step 2：检查库 Manifest 合并结果**

  Run: `./gradlew :core:image:compileDebugKotlin :app:processDebugManifest`

  Expected: 依赖解析、编译和 Manifest 合并成功；app 的最低 SDK 仍为 26。若合并要求更高版本，按项目当前 26 floor 不继续改动 floor。

**完成条件：** 固定 artifact 在当前项目可解析/编译，合并后的 app `minSdk` 仍为 26。

### Task 2: 接入选定 MediaPipe 模型

**文件：**
- 修改：`gradle/libs.versions.toml`
- 修改：`core/image/build.gradle.kts`
- 创建：`core/image/src/main/assets/selfie_multiclass_256x256.tflite`
- 创建：`core/image/src/test/kotlin/com/luma/core/image/workflow/BundledSegmentationModelTest.kt`

**接口：**
- 消费：Task 1 确认的 artifact 版本和 SDK 策略。
- 产出：可由 Android `ImageSegmenter` 从 APK assets 本地加载的固定模型路径；版本必须固定，不用 `latest.release`。

- [x] **Step 1：写模型资源打包测试**

  `selectedSegmentationModelIsBundledAndMatchesChecksum`：断言所选模型存在于 `:core:image` assets、长度非零且 SHA-256 匹配。

- [x] **Step 2：运行测试确认模型尚未打包时失败**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*BundledSegmentationModelTest*'`

  Expected: 因所选模型资源尚未加入 `src/main/assets` 而失败。

- [x] **Step 3：添加固定版本依赖和模型文件**

  使用 SelfieMulticlass 模型卡对应文件，核对 Apache-2.0 许可并记录模型来源与 SHA-256。

- [x] **Step 4：重新运行打包测试及依赖编译**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*BundledSegmentationModelTest*' :core:image:dependencies :core:image:compileDebugKotlin`

  Expected: 固定 artifact 可解析、SelfieMulticlass 模型随应用打包，且符合确认的 `minSdk` 策略。

### Task 3: 实现 MediaPipe 蒙版适配与抠图后处理

**文件：**
- 创建：`core/image/src/main/kotlin/com/luma/core/image/workflow/MediaPipeSubjectSegmenter.kt`
- 修改：`core/image/src/main/kotlin/com/luma/core/image/PortraitCutout.kt`
- 创建：`core/image/src/test/kotlin/com/luma/core/image/PortraitCutoutTest.kt`
- 创建：`core/image/src/test/kotlin/com/luma/core/image/workflow/MediaPipeSubjectSegmenterTest.kt`
- 创建：`core/image/src/test/kotlin/com/luma/core/image/BitmapLoaderTest.kt`

**接口：**
- 产出：`MediaPipeSubjectSegmenter(context: Context, modelAssetPath: String) : SubjectSegmenter`，加载 SelfieMulticlass 的固定模型文件。
- `matte(photo)` 在 `RunningMode.IMAGE` 运行，使用 SelfieMulticlass 类别 0 的背景置信度，以 `1 - backgroundConfidence` 作为人物置信度。
- `PortraitCutout.confidenceMaskToMatte(source: Bitmap, personConfidence: FloatArray): Bitmap` 保留来源 RGB，并以软 alpha 输出同尺寸图。
- 为单元测试提供内部 `PersonConfidenceInference.infer(photo: Bitmap): FloatArray` seam；输出长度必须等于 `photo.width * photo.height`，值域为 `[0, 1]`。

- [x] **Step 1：写类别映射、alpha 蒙版和无人像测试**

  `MediaPipeSubjectSegmenterTest.selfieMulticlassUsesNonBackgroundConfidence` 用类别 0 为背景的固定 confidence 数组，断言人物置信度为 `1 - backgroundConfidence`。`PortraitCutoutTest.confidenceMaskProducesFullSizeSoftAlpha` 输入 `0.0 / 0.5 / 1.0` 并断言同尺寸、背景/过渡/主体 alpha；`emptyPersonMaskThrowsNoPerson` 断言全零蒙版抛出 `NO_PERSON`；`nonArgbInputPreservesDimensions` 覆盖非 `ARGB_8888` 来源。`BitmapLoaderTest.exifRotationAppliedBeforeMatte` 验证 EXIF 旋转后的图像尺寸用于分割。

- [x] **Step 2：运行测试确认行为缺失时失败**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*PortraitCutoutTest*' --tests '*MediaPipeSubjectSegmenterTest*'`

  Expected: 新的置信度映射测试先失败。

- [x] **Step 3：实现置信度映射与 MediaPipe adapter**

  将 MediaPipe confidence masks 转成 `SubjectSegmenter` 所需的软蒙版，保留 `PortraitCutout` 的来源尺寸和无人物错误语义。

- [x] **Step 4：运行核心分割测试**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*PortraitCutoutTest*' --tests '*MediaPipeSubjectSegmenterTest*' --tests '*BitmapLoaderTest*'`

  Expected: 模型通道映射、尺寸、非 ARGB 输入与 `NO_PERSON` 测试通过；不将软蒙版二值化。

### Task 4: 将所选分割器接入相机工作流

**文件：**
- 修改：`app/src/main/kotlin/com/luma/app/LumaApplication.kt`
- 修改：`core/data/src/main/kotlin/com/luma/core/data/processor/WorkProcessor.kt`
- 删除：`core/image/src/main/kotlin/com/luma/core/image/workflow/MlKitSubjectSegmenter.kt`
- 修改：`core/image/build.gradle.kts`
- 修改：`gradle/libs.versions.toml`（移除 ML Kit Selfie Segmentation）
- 修改：`core/image/src/main/kotlin/com/luma/core/image/PortraitCutout.kt`

**接口：**
- 用同一线程安全的分割器实现替换所有用户确认的入口；MediaPipe `ImageSegmenter` 访问串行化。
- `LumaApplication` 将同一个 `SubjectSegmenter` 实例注入 `WorkflowEngine` 和 `WorkProcessor`。
- `WorkProcessor` 接收 `SubjectSegmenter`；`PortraitCutout.cut(source: Bitmap, segmenter: SubjectSegmenter): Bitmap` 使用它生成透明抠图。原图和输出尺寸保持不变。

- [x] **Step 1：写并发调用测试**

  用 Task 3 的 `PersonConfidenceInference` fake；`MediaPipeSubjectSegmenterTest.concurrentMatteCallsKeepEachInputMaskAssociated` 断言两个并发输入各自得到对应蒙版，并且底层 inference 最大并发数为 1。

- [x] **Step 2：运行测试确认并发保护缺失**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*MediaPipeSubjectSegmenterTest*'`

  Expected: 假 inference 检测到并行进入时失败。

- [x] **Step 3：序列化 inference 并接线**

  保护共享 `ImageSegmenter` 调用；由 `LumaApplication` 创建并注入，`WorkProcessor` 的 `PortraitCutout.cut` 使用同一分割器。

- [x] **Step 4：移除 ML Kit 实现与依赖**

  用户已选择共享迁移并明确不保留 ML Kit 回退；两个入口迁移后删除 ML Kit 适配器、依赖和旧版本配置。

- [x] **Step 5：运行相关模块测试**

  Run: `./gradlew :core:image:testDebugUnitTest :core:data:testDebugUnitTest :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest :app:testDebugUnitTest`

  Expected: 原有抠图与贴图工作流不回归，来源尺寸保持，处理失败明确报告。

### Task 5: 更新文档并进行设备验收

**文件：**
- 修改：`README.md`

- [x] **Step 1：记录离线模型与平台要求**

  更新技术栈、模型来源/许可、所选模型及实际 `minSdk` 决策。

- [x] **Step 2：记录实体测试状态**

  用户已验证所选模型的边缘效果；由于测试机将断开，本任务不执行实体测试，并在交付说明中注明最终 APK 尚未在设备上实测。

- [x] **Step 3：运行最终测试、构建和隐私检查**

  Run: `./gradlew :core:workflow:test :core:image:testDebugUnitTest :core:data:testDebugUnitTest :core:model:test :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:verifyDebugPrivacy :app:verifyReleasePrivacy`

  Expected: 所选模型打包进应用；Debug/Release 隐私检查通过；无运行时模型下载。
