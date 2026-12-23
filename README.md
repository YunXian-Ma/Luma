# Luma

Luma 是一款**本地优先（Local-First）的移动端原生 AI 影像创作应用**，围绕「素材收集 → AI 创作 → 社交分享」的核心流程构建。

---

## 一、项目介绍

Luma 以手机相机为唯一默认入口，结合本地图像处理、移动传感器与本地图库管理能力，帮助用户无需专业修图或设计技能，即可将日常拍摄或导入的素材快速转化为富有视觉表现力的社交分享作品。

### 核心特性

- **打开即拍（Camera-First）**：启动直接进入独立的纯净取景界面，无底栏或信息流干扰；点相机图库入口后才进入图库空间。
- **非破坏性本地图库（Non-Destructive Gallery）**：所有拍摄与导入素材均安全保存于应用私有存储，AI 加工与滤镜创作仅生成衍生作品，随时可回溯原始素材。
- **四栏图库空间**：进入后默认打开“图库”，底栏提供“相机 / 图库 / 时刻 / 我的”，正中是应用图标按钮，点一下回到取景拍摄；底栏是贴底的不透明纸面，内容不会从下方透出来。
- **预置相机管理**：“相机”栏展示共享的相机轮盘，可解锁、应用或隐藏预置相机，并长按卡片排序。除原生、抠图、九宫格、GIF 四个代码内置模式外，其余相机全部由数据驱动：一个资源包目录加数据库记录即可新增，名称、描述与封面都来自记录。目前有 7 台 AI 模板相机（盒装手办、表情包、名画贵族、悬赏通缉、黏土小人、霓虹都市、方块合影）、3 台 AI 动图相机（魔性摇摆、喷嚏火箭、泡泡糖爆炸——生图模型画出 2×2 或 3×3 分格动画，再在本机切块编码成循环 GIF）和 3 台本地贴图相机。模型偶尔原样返回模板时会自动重试一次。贴图相机合成时会做高斯羽化与边缘去色、人物与背景的色彩匹配、背景光包裹和柔和的落地阴影，让人像像是在场景里拍的。转盘上每台相机（包括原生、抠图、九宫格、GIF）都有封面图，封面随手机方向转正，选中后封面保留在快门圈中。AI 相机在端侧定位人脸、裁出面部特写作为身份参考，与模板图和提示词一起发给生图模型，输出保持模板比例；贴图相机全程在本机合成。
- **照片与相册**：“图库”提供“全部 / 最近 / 自建相册”，以叠放卡片浏览照片集，可多选迁移、分享、删除；点开照片集左右滑动，照片按自身比例无边框展示（抠图的透明区域直接留空），双指捏合或双击即可放大，单击进入全屏沉浸查看；用相机轮盘再创作，上滑删除可撤销。
- **时刻**：原图按年份、周末和连续拍摄形成图集，点开后可浏览该图集的照片；不推断地点、人物或语义事件。照片切换不增加声音功能。
- **相机馆与我的**：“相机”栏是一座小型相机馆——转盘以胶片条预览，每台相机是一张贴着纸胶带、微微倾斜的拍立得，未解锁的相机是黑白照片加火漆封印，解锁时颜色逐渐回来；点 ＋ 挂上转盘，长按拖动排序。“我的”是一间私人暗房：统计照片、AI 作品与收藏相机，成就墙点亮里程碑徽章，存储空间按原图 / 作品 / 相机包 / 缓存分段显示并可一键清理缓存，还能推荐给朋友、查看隐私说明。语言设置读取 `app/src/main/res/xml/locales_config.xml`，新增日语、印地语等只需加 `values-xx` 文案和一行 `<locale>`。生图服务的 Base URL、API Key 与模型名称藏在“实验室”里——在“关于”卡片上连续点击版本号 7 次才会打开。
- **相机设置**：右上角齿轮可选照片比例、参考线、水平仪与 3 秒／10 秒倒计时。
- **隐私与本地优先**：不含账号、信息流和遥测上报；在线 AI 默认关闭，首次使用 AI 相机时会先请求授权。获准后，端侧抠出的人像、所选资源包示例图和对应提示词才会发送给已配置的生图模型；“我的”页可随时撤销授权。贴图相机、内置相机效果、GIF 与图库处理均在设备上完成。原始媒体仍保存在应用私有存储，模型输出为衍生文件。Release 包含普通的 `INTERNET` 权限以支持用户配置的生图服务，但 APK 不内置 API 密钥，未授权时不会发送 AI 请求。

应用禁用系统备份；每台相机有独立 ZIP 资源包且不使用汇总 manifest。当前由 APK 内置包模拟按需下载：点击解锁只安装该相机的包，成功后才标记解锁；应用启动时不会下载所有相机资源。来源接口按 `cameraKey` 获取单包，可替换为后续网络下载实现。贴图相机使用随 APK 打包的 MediaPipe SelfieMulticlass 模型，在设备上本地分割，不运行时下载模型或上传图像。构建检查会验证合并后的 Manifest，仅允许图像生成所需的网络权限，并拒绝短信、安装应用和未使用的遥测组件，同时验证备份关闭；可单独运行 `./gradlew :app:verifyDebugPrivacy :app:verifyReleasePrivacy`。这些检查不代表厂商安全扫描一定通过；发现告警时应核对具体 APK、签名和检测详情。主动分享使用 Android 分享面板，接收应用的联网行为不由 Luma 控制。

---

## 二、技术栈与上游源码

| 领域 | 技术选型 | 源码 / 官方文档 |
| :--- | :--- | :--- |
| **开发语言** | Kotlin 2.4.10、Coroutines 1.9.0、Kotlinx Serialization 1.8.1 | [Kotlin](https://github.com/JetBrains/kotlin)、[Coroutines](https://github.com/Kotlin/kotlinx.coroutines)、[Serialization](https://github.com/Kotlin/kotlinx.serialization) |
| **构建工具** | Gradle 9.6.0（Kotlin DSL + Version Catalog + `build-logic` Convention Plugins）、AGP 9.5.2 | [Gradle](https://github.com/gradle/gradle)、[AGP 官方源码（Google Git）](https://android.googlesource.com/platform/tools/base/) |
| **Target / Compile SDK** | `compileSdk = 37` | [Android SDK / API 参考](https://developer.android.com/tools/releases/platforms) |
| **Minimum SDK** | `minSdk = 26`；保留项目现有最低版本，尽管官方安装指南写 API 28、Tasks Vision 1.2.3 AAR 声明 API 24；API 26/27 尚未实体设备验证 | [MediaPipe Android 环境要求](https://developers.google.com/edge/mediapipe/solutions/setup_android) |
| **UI 框架** | Jetpack Compose（Compose BOM 2026.02.01、Material 3、自定义 `LumaTheme` 设计系统） | [AndroidX 源码仓库](https://github.com/androidx/androidx) |
| **路由导航** | Jetpack Navigation Compose 2.10.2 | [AndroidX 源码仓库](https://github.com/androidx/androidx) |
| **相机与多媒体** | AndroidX CameraX 1.7.0（Core / Camera2 / Lifecycle / Video / View）、Coil 3.6.3（Compose / GIF / Video） | [CameraX / AndroidX](https://github.com/androidx/androidx)、[Coil](https://github.com/coil-kt/coil) |
| **GIF 编码** | Square gifencoder 0.10.1（纯 Java，Apache-2.0；每帧独立 256 色中值切分调色板 + Floyd-Steinberg 抖动） | [Square gifencoder](https://github.com/square/gifencoder) |
| **端侧 AI** | MediaPipe Tasks Vision 1.2.3 + 打包的 SelfieMulticlass `selfie_multiclass_256x256.tflite`（Apache-2.0）；离线推理，不运行时下载模型 | [MediaPipe 源码](https://github.com/google-ai-edge/mediapipe)、[Image Segmenter Android 指南](https://developers.google.com/edge/mediapipe/solutions/vision/image_segmenter/android)、[模型卡与许可](https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-Selfie-Multiclass) |
| **本地存储与数据库** | AndroidX SQLite Bundled 2.6.2（SQLite 3.37+ `STRICT` 表 + `WAL` 模式） | [AndroidX SQLite 封装](https://github.com/androidx/androidx)、[SQLite 源码](https://github.com/sqlite/sqlite) |
| **后台任务** | AndroidX WorkManager 2.12.0 | [AndroidX 源码仓库](https://github.com/androidx/androidx) |
| **在线模型 API** | Ktor 3.6.2（供应商无关 `ImageModelClient`；“我的”页可配置 OpenAI 兼容生图服务） | [Ktor](https://github.com/ktorio/ktor) |
| **单元测试** | JUnit 4.13.2、Robolectric 4.18.1（`Canvas` / `Bitmap` JVM 测试） | [JUnit 4](https://github.com/junit-team/junit4)、[Robolectric](https://github.com/robolectric/robolectric) |

> **AI 服务配置** 首次在“我的 → 关于”连续点击版本号 7 次进入实验室，填写 HTTP 或 HTTPS Base URL、API Key 和模型名称，可另填服务名称。HTTP 会明文传输 API Key、照片和提示词。
>
> 使用 `gpt-image-*` 或 `chatgpt-image-*` 时，Luma 通过 `/images/edits` 依次上传用户图和可选的模板图。中转服务需支持 multipart 文件上传和多图转发。其他模型沿用 `/images/generations` 的 `extra_body.image` 扩展。只需填写基础地址（如以 `/v1` 结尾），应用会自动拼接接口路径。
>
> 第一套配置保存后自动选中。之后在“我的 → 生图服务”添加备用配置、编辑、删除或手动切换。切换服务或修改当前连接参数后，需要重新开启 AI 上传授权。删除当前服务后，手动选择其他服务即可继续使用。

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

> Windows PowerShell 环境下可使用 `.\gradlew.bat assembleDebug` / `.\gradlew.bat installDebug` / `.\gradlew.bat assembleRelease`。

### 正式安装

`installDebug` 用于开发调试，会安装 `debuggable=true` 的 Debug APK，部分手机管家可能会对此类包显示风险提示。正式安装或分发时使用 Release APK：

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Release APK 不开启调试，并使用 `signing/` 目录中的 Luma 签名证书。该目录已加入 `.gitignore`，不会提交。新克隆仓库如果没有签名文件，先生成本地证书：

```bash
mkdir -p signing && PASS=$(LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 32)
keytool -genkeypair -keystore signing/luma.jks -storetype PKCS12 -alias luma -keyalg RSA -keysize 4096 \
  -validity 10950 -storepass "$PASS" -keypass "$PASS" -dname "CN=Luma, OU=Luma Camera, O=Luma Studio, C=CN"
printf 'storeFile=luma.jks\nstorePassword=%s\nkeyAlias=luma\nkeyPassword=%s\n' "$PASS" "$PASS" > signing/signing.properties
```

Debug 与 Release 使用同一份本地签名。保留签名文件才能覆盖安装已有版本。换证书后 Android 会拒绝覆盖旧签名版本，需先卸载旧版。厂商安全软件仍可能根据自身规则提示风险，遇到提示时应核对扫描器名称和具体检测项。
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
│   ├── creation/               # 供应商无关图像模型接口、适配器与预置提示词资源
│   ├── common/                 # 纯 Kotlin 通用工具与协程分发器
│   ├── designsystem/           # Compose 设计系统（LumaTheme、颜色、字阶、通用组件）
│   ├── ui/                     # 跨功能复用的业务 UI 组件
│   ├── database/               # 本地 SQLite 数据库、DAO 与版本迁移（schema v8，STRICT + WAL）
│   ├── storage/                # 应用私有文件存储与 MediaStore 导出管理
│   ├── data/                   # 数据仓库实现（Repositories）、工作流成片与数据源协调
│   ├── media/                  # 音视频与媒体编解码处理
│   ├── image/                  # 图像处理、工作流合成、切图、GIF 与 MediaPipe 人像分割
│   └── sensor/                 # 陀螺仪、加速度计等移动设备传感器封装
├── feature/                    # 业务功能层（各模块相互独立，仅依赖 core 与 service）
│   ├── camera/                 # 相机取景与拍摄首页
│   ├── gallery/                # 照片时间线、相册管理、时刻图集与版本化相机资源包
│   └── settings/               # 我的：语言、版本与隐私说明
├── service/                    # 后台服务层
│   └── worker/                 # WorkManager 异步创作与导出任务队列
└── docs/                       # 项目文档与设计资产
    ├── prd/                    # 产品需求文档（v1.0.0 / v1.0.1）
    ├── prototype/              # 交互式高保真 HTML 原型与视觉规范
    ├── database/               # SQLite 数据库 Schema 与设计文档
    └── develop/                # plan/ 为当前计划占位；archive/ 存放已完成的 Android 实现指南
```
