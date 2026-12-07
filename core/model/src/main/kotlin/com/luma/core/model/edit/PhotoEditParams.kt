package com.luma.core.model.edit

import kotlinx.serialization.Serializable

enum class CropAspect(val ratio: Float?) {
    FREE(null),
    SQUARE(1f),
    RATIO_4_3(4f / 3f),
    RATIO_3_4(3f / 4f),
    RATIO_16_9(16f / 9f),
    RATIO_9_16(9f / 16f),
}

enum class EditBlurMode {
    NONE,
    PORTRAIT_BG,
    LOCAL,
    RADIAL,
}

enum class EditFilterPreset {
    ORIGINAL,
    FILM,
    BW,
    VINTAGE,
    CINEMA,
    LUT_FRESH,
    LUT_CYBER,
}

/** Non-destructive edit state for a gallery photo. */
@Serializable
data class PhotoEditParams(
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val cropAspect: CropAspect = CropAspect.FREE,
    val rotationQuarterTurns: Int = 0,
    val straightenDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val perspectiveVertical: Float = 0f,
    val perspectiveHorizontal: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val blurMode: EditBlurMode = EditBlurMode.NONE,
    val blurStrength: Float = 0.55f,
    val blurCenterX: Float = 0.5f,
    val blurCenterY: Float = 0.5f,
    val blurRadius: Float = 0.28f,
    val filterPreset: EditFilterPreset = EditFilterPreset.ORIGINAL,
    val filterIntensity: Float = 1f,
) {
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

    val hasColorChanges: Boolean
        get() = kotlin.math.abs(brightness) > 0.005f ||
            kotlin.math.abs(contrast - 1f) > 0.005f ||
            kotlin.math.abs(saturation - 1f) > 0.005f ||
            kotlin.math.abs(temperature) > 0.005f ||
            kotlin.math.abs(tint) > 0.005f

    val hasBlurChanges: Boolean
        get() = blurMode != EditBlurMode.NONE && blurStrength > 0.01f

    val hasFilterChanges: Boolean
        get() = filterPreset != EditFilterPreset.ORIGINAL && filterIntensity > 0.01f

    val isIdentity: Boolean
        get() = !hasGeometryChanges && !hasColorChanges && !hasBlurChanges && !hasFilterChanges
}
