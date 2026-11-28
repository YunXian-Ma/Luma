# Luma

Luma 是一款**本地优先（Local-First）的移动端原生 AI 影像创作应用**，围绕「素材收集 → AI 创作 → 社交分享」的核心流程构建。

---

## 一、项目介绍

Luma 以手机相机为唯一默认入口，结合本地端侧 AI、移动传感器与本地图库管理能力，帮助用户无需专业修图或设计技能，即可将日常拍摄或导入的素材快速转化为富有视觉表现力的社交分享作品。

### 核心特性

- **打开即拍（Camera-First）**：启动直接进入纯净取景界面，无开屏或信息流广告干扰，支持照片拍摄、视频录制与连拍捕获。
- **非破坏性本地图库（Non-Destructive Gallery）**：所有拍摄与导入素材均安全保存于应用私有存储，AI 加工与滤镜创作仅生成衍生作品，随时可回溯原始素材。
- **AI 与创意工作室（Creative Studios）**：
  - **AI 人像抠图与魔法揭示（Reveal）**：基于端侧人像分割与传感器交互，打造趣味视觉揭示效果。
  - **九宫格切图（Studio Splitter）**：一键生成适配社交平台分享的多宫格切图。
  - **GIF 创作（Studio GIF）**：将连拍或图像序列快速合成为趣味动态 GIF。
  - **视频合成（Studio Video）**：支持本地轻量视频片段处理与导出。
- **隐私与完全离线**：移除网络权限与遥测上报，所有 AI 推理、图像处理与数据存储均在设备本地完成。

---

## 二、技术栈

| 领域 | 技术选型 |
| :--- | :--- |
| **开发语言** | Kotlin 2.4.10（Coroutines + Flow + Kotlinx Serialization） |
| **构建工具** | Gradle 9.6.0（Kotlin DSL + Version Catalog + `build-logic` Convention Plugins）、AGP 9.5.2 |
| **Target / Compile SDK** | `compileSdk = 37` |
| **UI 框架** | Jetpack Compose（Compose BOM 2026.02.01、Material 3、自定义 `LumaTheme` 设计系统） |
| **路由导航** | Jetpack Navigation Compose 2.10.2 |
| **相机与多媒体** | AndroidX CameraX 1.7.0（Core / Camera2 / Lifecycle / Video / View）、Coil 3.6.3（Compose / GIF / Video） |
| **端侧 AI** | Google ML Kit Selfie Segmentation 16.0.0-beta6（离线内置模型） |
| **本地存储与数据库** | AndroidX SQLite Bundled 2.6.2（SQLite 3.37+ `STRICT` 表 + `WAL` 模式） |
| **后台任务** | AndroidX WorkManager 2.12.0 |
| **单元测试** | JUnit 4.13.2 |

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
│   ├── common/                 # 纯 Kotlin 通用工具与协程分发器
│   ├── designsystem/           # Compose 设计系统（LumaTheme、颜色、字阶、通用组件）
│   ├── ui/                     # 跨功能复用的业务 UI 组件
│   ├── database/               # 本地 SQLite 数据库、DAO 与版本迁移（STRICT + WAL）
│   ├── storage/                # 应用私有文件存储与 MediaStore 导出管理
│   ├── data/                   # 数据仓库实现（Repositories）与数据源协调
│   ├── camera/                 # CameraX 相机控制封装
│   ├── media/                  # 音视频与媒体编解码处理
│   ├── image/                  # 图像处理、切图、GIF 生成与 ML Kit 端侧推理封装
│   └── sensor/                 # 陀螺仪、加速度计等移动设备传感器封装
├── feature/                    # 业务功能层（各模块相互独立，仅依赖 core 与 service）
│   ├── camera/                 # 相机取景与拍摄首页
│   ├── gallery/                # 本地图库与素材/作品管理
│   ├── reveal/                 # 趣味揭示与传感器交互展示
│   ├── studio-splitter/        # 九宫格/多宫格切图工作室
│   ├── studio-gif/             # GIF 动画制作工作室
│   └── studio-video/           # 视频处理工作室
├── service/                    # 后台服务层
│   └── worker/                 # WorkManager 异步创作与导出任务队列
└── docs/                       # 项目文档与设计资产
    ├── prd/                    # 产品需求文档（v1.0.0 / v1.0.1）
    ├── prototype/              # 交互式高保真 HTML 原型与视觉规范
    ├── database/               # SQLite 数据库 Schema 与设计文档
    └── develop/                # Android 架构与分阶段实现指南
```
