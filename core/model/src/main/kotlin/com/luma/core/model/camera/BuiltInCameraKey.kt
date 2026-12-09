package com.luma.core.model.camera

/**
 * 由代码硬编码实现的四种内置拍摄模式对应的 `profile_key` 常量。
 *
 * 资源包相机（AI 相机与贴纸相机）仅以数据驱动：由 `camera_profile` 记录搭配资源包构成，按工作流模式识别，不在此列举。
 */
object BuiltInCameraKey {
    /** 原生直出拍照模式。 */
    const val NATIVE = "native"
    /** 人像抠图模式。 */
    const val CUTOUT = "cutout"
    /** 九宫格切图模式。 */
    const val NINE_GRID = "nine-grid"
    /** GIF 动图拍摄/合成模式。 */
    const val GIF = "gif"
}
