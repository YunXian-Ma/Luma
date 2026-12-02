# MediaPipe 人像分割设计

## 目标

使用用户已选定的 MediaPipe SelfieMulticlass 端侧分割，改善头发、肩部和衣物边缘；保留原图、离线处理及现有抠图/贴图工作流。用户确认不保留 ML Kit 回退，并已为现有版本打 tag。

## 当前实现

- `core/image/.../PortraitCutout.kt` 使用 ML Kit Selfie Segmentation，读取置信度蒙版，将 `0.35–0.75` 的区间映射为柔和 alpha，并提供透明背景裁切。
- `MlKitSubjectSegmenter` 把上述实现接入 `WorkflowEngine`，用于三台本地贴图相机。
- `WorkProcessor` 也调用 `PortraitCutout.cut`，用于内置“抠图”相机。
- 项目当前 `minSdk = 26`；两条分割路径都在本机运行，不上传图片。

## 模型与架构决定

- 使用 MediaPipe Tasks `ImageSegmenter` 的 `IMAGE` 模式和 `confidenceMasks`；SelfieMulticlass 的类别为背景、头发、身体皮肤、面部皮肤、衣物和配饰，人物置信度按 `1 - backgroundConfidence` 组合。
- 所选模型文件随应用打包；运行时不下载模型、不请求网络。
- 移除 ML Kit 及回退路径；用共享 MediaPipe 后端替换内置抠图和贴图相机中的人物分割。

## 平台约束

Google 的 MediaPipe Tasks Android 安装指南要求 `minSdk = 28`，但 Google Maven `tasks-vision:1.2.3` AAR Manifest 声明 `minSdkVersion = 24`；Luma 当前为 `26`。计划按实际 AAR 元数据固定 `1.2.3`，保留 `minSdk = 26`，并用 Gradle Manifest 合并验证；官方文档与 AAR 元数据的差异作为 API 26/27 未真机验证风险记录。用户已验证模型边缘；本次不做实体设备测试。

## 质量要求

- 分割蒙版与输入位图尺寸一致；贴图输出保持实际输入位图尺寸。
- 无人像时仍明确返回 `LumaException(NO_PERSON)`，不生成全透明的成功结果。
- 推理在后台执行；不在取景器中实时分割，不覆盖原图。
- 在用户提供的测试照片上复核头发、肩部和衣物边缘的毛边/光晕，并记录处理耗时。

## 参考

- [MediaPipe 源码仓库](https://github.com/google-ai-edge/mediapipe)
- [Image Segmenter Android 指南](https://developers.google.com/edge/mediapipe/solutions/vision/image_segmenter/android)
- [MediaPipe Android 环境与 SDK 要求](https://developers.google.com/edge/mediapipe/solutions/setup_android)
- [SelfieSegmenter 方形模型卡](https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-Selfie-Square)
- [SelfieMulticlass 模型卡](https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-Selfie-Multiclass)
