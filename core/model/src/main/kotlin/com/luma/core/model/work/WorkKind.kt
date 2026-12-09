package com.luma.core.model.work

/**
 * 创作任务类型枚举，整数编码 [code] 对应数据库 `creative_work.work_kind`。
 */
enum class WorkKind(val code: Int) {
    /** 普通相机拍照。 */
    CAMERA_PHOTO(0),
    /** AI 静态图重绘/风格化。 */
    AI_STILL(1),
    /** AI 动态效果生成。 */
    AI_MOTION(2),
    /** GIF 动图拍摄或合成。 */
    GIF(3),
    /** 多宫格切图。 */
    IMAGE_SPLIT(4),
    /** 视频录制。 */
    VIDEO(5),
    /** 视频抽帧导出图片。 */
    VIDEO_FRAMES(6),
    /** 动作连拍/残影序列合成。 */
    ACTION_SEQUENCE(7);

    companion object {
        /** 根据数据库整数编码还原 [WorkKind]。 */
        fun from(code: Int) = entries.first { it.code == code }
    }
}
