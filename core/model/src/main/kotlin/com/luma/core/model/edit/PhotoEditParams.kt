package com.luma.core.model.edit

import kotlinx.serialization.Serializable

/** 裁剪画幅比例预设，[ratio] 为宽高比（`null` 表示自由比例）。 */
enum class CropAspect(val ratio: Float?) {
    /** 自由裁剪比例。 */
    FREE(null),
    /** 1:1 正方形。 */
    SQUARE(1f),
    /** 4:3 横向比例。 */
    RATIO_4_3(4f / 3f),
    /** 3:4 竖向比例。 */
    RATIO_3_4(3f / 4f),
    /** 16:9 宽屏比例。 */
    RATIO_16_9(16f / 9f),
    /** 9:16 竖屏比例。 */
    RATIO_9_16(9f / 16f),
}

/** 照片编辑中的背景/局部虚化模式。 */
enum class EditBlurMode {
    /** 无虚化效果。 */
    NONE,
    /** 人像背景虚化。 */
    PORTRAIT_BG,
    /** 局部区域虚化。 */
    LOCAL,
    /** 径向渐变虚化。 */
    RADIAL,
}

/** 照片编辑内置滤镜与 LUT 预设。 */
enum class EditFilterPreset {
    /** 原图无滤镜。 */
    ORIGINAL,
    /** 胶片风格。 */
    FILM,
    /** 黑白风格。 */
    BW,
    /** 复古风格。 */
    VINTAGE,
    /** 电影感风格。 */
    CINEMA,
    /** 清新 LUT 预设。 */
    LUT_FRESH,
    /** 赛博 LUT 预设。 */
    LUT_CYBER,
}

/**
 * 画廊照片的非破坏性编辑参数状态，支持序列化存储并在不修改原图的前提下重放编辑效果。
 */
@Serializable
data class PhotoEditParams(
    /** 归一化裁剪左边界（0..1）。 */
    val cropLeft: Float = 0f,
    /** 归一化裁剪上边界（0..1）。 */
    val cropTop: Float = 0f,
    /** 归一化裁剪右边界（0..1）。 */
    val cropRight: Float = 1f,
    /** 归一化裁剪下边界（0..1）。 */
    val cropBottom: Float = 1f,
    /** 当前选中的裁剪比例预设。 */
    val cropAspect: CropAspect = CropAspect.FREE,
    /** 90 度顺时针旋转次数（按 4 取模）。 */
    val rotationQuarterTurns: Int = 0,
    /** 自由拉直微调角度（单位：度）。 */
    val straightenDeg: Float = 0f,
    /** 是否水平镜像翻转。 */
    val flipHorizontal: Boolean = false,
    /** 垂直透视矫正强度。 */
    val perspectiveVertical: Float = 0f,
    /** 水平透视矫正强度。 */
    val perspectiveHorizontal: Float = 0f,
    /** 亮度偏移（0 为原始亮度）。 */
    val brightness: Float = 0f,
    /** 对比度倍率（1 为原始对比度）。 */
    val contrast: Float = 1f,
    /** 饱和度倍率（1 为原始饱和度）。 */
    val saturation: Float = 1f,
    /** 色温偏移（0 为原始色温）。 */
    val temperature: Float = 0f,
    /** 色调偏移（0 为原始色调）。 */
    val tint: Float = 0f,
    /** 虚化模式。 */
    val blurMode: EditBlurMode = EditBlurMode.NONE,
    /** 虚化强度（0..1）。 */
    val blurStrength: Float = 0.55f,
    /** 虚化焦点归一化 X 坐标（0..1）。 */
    val blurCenterX: Float = 0.5f,
    /** 虚化焦点归一化 Y 坐标（0..1）。 */
    val blurCenterY: Float = 0.5f,
    /** 虚化清晰区域归一化半径。 */
    val blurRadius: Float = 0.28f,
    /** 滤镜或 LUT 预设。 */
    val filterPreset: EditFilterPreset = EditFilterPreset.ORIGINAL,
    /** 滤镜叠加强度（0..1）。 */
    val filterIntensity: Float = 1f,
) {
    /** 是否包含几何变换（裁剪、旋转、拉直、翻转或透视），使用浮点容差避免精度抖动误判。 */
    val hasGeometryChanges: Boolean
        get() = cropLeft > 0.001f ||
            cropTop > 0.001f ||
            cropRight < 0.999f ||
            cropBottom < 0.999f ||
            (rotationQuarterTurns and 3) != 0 ||
            kotlin.math.abs(straightenDeg) > 0.05f ||
            flipHorizontal ||
            kotlin.math.abs(perspectiveVertical) > 0.005f ||
            kotlin.math.abs(perspectiveHorizontal) > 0.005f

    /** 是否包含色彩调整（亮度、对比度、饱和度、色温或色调）。 */
    val hasColorChanges: Boolean
        get() = kotlin.math.abs(brightness) > 0.005f ||
            kotlin.math.abs(contrast - 1f) > 0.005f ||
            kotlin.math.abs(saturation - 1f) > 0.005f ||
            kotlin.math.abs(temperature) > 0.005f ||
            kotlin.math.abs(tint) > 0.005f

    /** 是否启用了有效虚化效果。 */
    val hasBlurChanges: Boolean
        get() = blurMode != EditBlurMode.NONE && blurStrength > 0.01f

    /** 是否应用了有效滤镜效果。 */
    val hasFilterChanges: Boolean
        get() = filterPreset != EditFilterPreset.ORIGINAL && filterIntensity > 0.01f

    /** 是否为未做任何修改的恒等编辑状态。 */
    val isIdentity: Boolean
        get() = !hasGeometryChanges && !hasColorChanges && !hasBlurChanges && !hasFilterChanges
}
