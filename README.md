# Luma

Luma 是一款**本地优先（Local-First）的移动端原生 AI 影像创作应用**，围绕「素材收集 → AI 创作 → 社交分享」的核心流程构建。

---

## 一、项目介绍

Luma 以手机相机为唯一默认入口，结合本地图像处理、移动传感器与本地图库管理能力，帮助用户无需专业修图或设计技能，即可将日常拍摄或导入的素材快速转化为富有视觉表现力的社交分享作品。

### 核心特性

- **打开即拍（Camera-First）**：启动直接进入独立的纯净取景界面，无底栏或信息流干扰；点相机图库入口后才进入图库空间。
- **非破坏性本地图库（Non-Destructive Gallery）**：所有拍摄与导入素材均安全保存于应用私有存储，AI 加工与滤镜创作仅生成衍生作品，随时可回溯原始素材。
- **四栏图库空间**：进入后默认打开“图库”，底栏提供“相机 / 图库 / 时刻 / 我的”，正中是应用图标按钮，点一下回到取景拍摄；切换栏目不会重新进入相机。
- **相机管理与 AI 自定义相机**：“相机”栏预览轮盘，可开关自建相机、删除自建相机、长按卡片排序，并从这里创建。默认使用本地演示；Debug 构建配置了文本与生图 API 后，用户可以明确选择在线 AI 模式，使用模型设计相机、生成素材，并为自建工作流相机生成最终静态成片。内置相机锁定，不可删除；轮盘至少保留一台已应用的相机。
- **照片与相册**：“图库”提供“全部 / 最近 / 自建相册”，以叠放卡片浏览照片集，可多选迁移、分享、删除；点开照片集左右滑动，用相机轮盘再创作，上滑删除可撤销。
- **时刻**：原图按年份、周末和连续拍摄形成图集，点开后可浏览该图集的照片；不推断地点、人物或语义事件。照片切换不增加声音功能。
- **我的**：提供语言、版本与隐私说明。界面使用单一清爽配色（薄荷青强调色）和轻微毛玻璃卡片，底栏是悬浮的玻璃胶囊，不提供主题切换，也不使用贴纸装饰；相机轮盘封面是各自配色的柔和渐变圆底加白色简约图标（来自 `docs/prototype/icons.png`：相机、人像取景、九宫格、GIF 相机），横屏拍摄时图标随手机方向转正。
- **相机设置**：右上角齿轮可选照片比例、参考线、水平仪与 3 秒／10 秒倒计时。
- **隐私与本地优先**：不含账号、信息流和遥测上报；在线 AI 默认关闭，只有用户在创建相机页明确同意后才会发送模型请求。在线模式会将提示词及附加参考图发送给配置的服务商；自建工作流相机最终成片会发送拍摄照片和对应生成素材。内置相机效果、GIF、图库和本地演示继续在设备上处理。原始媒体仍保存在应用私有存储，模型输出为衍生文件。Release 构建不含模型密钥且不含网络权限。

应用禁用系统备份，移除 ML Kit 的遥测后端和调度组件。构建检查会验证合并后的 Manifest：仅 Debug 可有网络权限，Release、短信和安装应用权限均禁止，并验证备份关闭；可单独运行 `.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy`。这些检查不代表厂商安全扫描一定通过；发现告警时应核对具体 APK、签名和检测详情，不能直接认定为误报。主动分享使用 Android 分享面板，接收应用的联网行为不由 Luma 控制。

---

## 二、技术栈与上游源码

| 领域 | 技术选型 | 源码 / 官方文档 |
| :--- | :--- | :--- |
| **开发语言** | Kotlin 2.4.10、Coroutines 1.9.0、Kotlinx Serialization 1.8.1 | [Kotlin](https://github.com/JetBrains/kotlin)、[Coroutines](https://github.com/Kotlin/kotlinx.coroutines)、[Serialization](https://github.com/Kotlin/kotlinx.serialization) |
| **构建工具** | Gradle 9.6.0（Kotlin DSL + Version Catalog + `build-logic` Convention Plugins）、AGP 9.5.2 | [Gradle](https://github.com/gradle/gradle)、[AGP 官方源码（Google Git）](https://android.googlesource.com/platform/tools/base/) |
| **Target / Compile SDK** | `compileSdk = 37` | [Android SDK / API 参考](https://developer.android.com/tools/releases/platforms) |
| **UI 框架** | Jetpack Compose（Compose BOM 2026.02.01、Material 3、自定义 `LumaTheme` 设计系统） | [AndroidX 源码仓库](https://github.com/androidx/androidx) |
| **路由导航** | Jetpack Navigation Compose 2.10.2 | [AndroidX 源码仓库](https://github.com/androidx/androidx) |
| **相机与多媒体** | AndroidX CameraX 1.7.0（Core / Camera2 / Lifecycle / Video / View）、Coil 3.6.3（Compose / GIF / Video） | [CameraX / AndroidX](https://github.com/androidx/androidx)、[Coil](https://github.com/coil-kt/coil) |
| **GIF 编码** | Square gifencoder 0.10.1（纯 Java，Apache-2.0；每帧独立 256 色中值切分调色板 + Floyd-Steinberg 抖动） | [Square gifencoder](https://github.com/square/gifencoder) |
| **端侧 AI** | Google ML Kit Selfie Segmentation 16.0.0-beta6（离线内置模型） | [官方 Android 文档](https://developers.google.com/ml-kit/vision/selfie-segmentation/android)；ML Kit SDK 为闭源发布物，无公开 GitHub 源码仓库 |
| **本地存储与数据库** | AndroidX SQLite Bundled 2.6.2（SQLite 3.37+ `STRICT` 表 + `WAL` 模式） | [AndroidX SQLite 封装](https://github.com/androidx/androidx)、[SQLite 源码](https://github.com/sqlite/sqlite) |
| **后台任务** | AndroidX WorkManager 2.12.0 | [AndroidX 源码仓库](https://github.com/androidx/androidx) |
| **JSON Schema** | kotlinx-schema-generator-json 0.6.0（从 Kotlin Serialization descriptor 生成工具参数 schema） | [Kotlin kotlinx-schema](https://github.com/Kotlin/kotlinx-schema) |
| **在线模型 API** | OpenAI Kotlin 4.2.0（文本 Chat Completions / function calling）、Ktor 3.6.2（独立图像 API adapter 与 MockEngine 测试） | [OpenAI Kotlin](https://github.com/aallam/openai-kotlin)、[Ktor](https://github.com/ktorio/ktor) |
| **单元测试** | JUnit 4.13.2、Robolectric 4.18.1（`Canvas` / `Bitmap` JVM 测试） | [JUnit 4](https://github.com/junit-team/junit4)、[Robolectric](https://github.com/robolectric/robolectric) |

> **AI 服务配置：** Debug 构建从 Gradle 用户属性读取 `luma.ai.textBaseUrl`、`luma.ai.textApiKey`、`luma.ai.textModel`、`luma.ai.imageBaseUrl`、`luma.ai.imageApiKey`、`luma.ai.imageModel`。也兼容现有 `agnes.*` 属性名以便迁移。密钥只应保存在本机 `~/.gradle/gradle.properties` 或安全 CI 配置中；Debug APK 的编译期密钥可被提取，不可分发。Release 会清空这些字段并移除网络权限。文本 adapter 使用 OpenAI-compatible Chat Completions；图像能力通过独立的 `ImageModelClient` 接口接入，当前 inline-reference JSON 协议适配器可单独替换，不绑定 Agnes 命名模块。

---

## 三、快速开始

```bash
# 构建 Debug APK
./gradlew assembleDebug

# 构建并安装到已连接的 Android 设备或模拟器
./gradlew installDebug

# 运行单元测试
./gradlew testDebugUnitTest
```

> Windows PowerShell 环境下可使用 `.\gradlew.bat assembleDebug` / `.\gradlew.bat installDebug`。

---

## 四、项目结构

项目采用 Gradle 多模块分层架构（`app` / `feature` / `core` / `service`），严格隔离模块边界：

```text
Luma/
├── app/                        # 应用壳工程：Application 入口、MainActivity、全局导航组装 (LumaNavHost)
├── build-logic/                # Gradle 约定插件（Convention Plugins），统一管理多模块构建配置
├── core/                       # 核心基础层（不依赖任何 feature 或 service 模块）
│   ├── model/                  # 纯 Kotlin 领域模型（无 Android 依赖）
│   ├── workflow/               # 纯 Kotlin 相机工作流模型、严格校验与取景计划
│   ├── creation/               # 工具调度、供应商无关模型接口、OpenAI-compatible 适配器与提示词
│   ├── common/                 # 纯 Kotlin 通用工具与协程分发器
│   ├── designsystem/           # Compose 设计系统（LumaTheme、颜色、字阶、通用组件）
│   ├── ui/                     # 跨功能复用的业务 UI 组件
│   ├── database/               # 本地 SQLite 数据库、DAO 与版本迁移（schema v6，STRICT + WAL）
│   ├── storage/                # 应用私有文件存储与 MediaStore 导出管理
│   ├── data/                   # 数据仓库实现（Repositories）、工作流成片与数据源协调
│   ├── camera/                 # CameraX 相机控制封装
│   ├── media/                  # 音视频与媒体编解码处理
│   ├── image/                  # 图像处理、工作流合成、切图、GIF 与 ML Kit 人像分割
│   └── sensor/                 # 陀螺仪、加速度计等移动设备传感器封装
├── feature/                    # 业务功能层（各模块相互独立，仅依赖 core 与 service）
│   ├── camera/                 # 相机取景与拍摄首页
│   ├── gallery/                # 照片时间线、相册管理、时刻图集与照片集详情
│   └── settings/               # 我的：语言、版本与隐私说明
├── service/                    # 后台服务层
│   └── worker/                 # WorkManager 异步创作与导出任务队列
└── docs/                       # 项目文档与设计资产
    ├── prd/                    # 产品需求文档（v1.0.0 / v1.0.1）
    ├── prototype/              # 交互式高保真 HTML 原型与视觉规范
    ├── database/               # SQLite 数据库 Schema 与设计文档
    └── develop/                # plan/ 为当前计划占位；archive/ 存放已完成的 Android 实现指南
```
