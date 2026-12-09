package com.luma.core.model.camera

/**
 * 相机的渲染与工作流类型，整数编码 [code] 对应数据库 `camera_profile.camera_kind`。
 */
enum class CameraKind(val code: Int) {
    /** 标准直出相机。 */
    STANDARD(0),
    /** 实时参数滤镜特效相机。 */
    EFFECT(1),
    /** AI 重绘/风格化创作相机。 */
    AI(2),
    /** GIF 动图相机。 */
    GIF(3),
    /** 九宫格/多格切图相机。 */
    SPLIT(4),
    /** 视频录制相机。 */
    VIDEO(5);

    companion object {
        /** 根据数据库整数编码还原 [CameraKind]。 */
        fun from(code: Int) = entries.first { it.code == code }
    }
}
