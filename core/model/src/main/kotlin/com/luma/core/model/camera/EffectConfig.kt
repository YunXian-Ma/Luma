package com.luma.core.model.camera

import com.luma.core.model.LumaJson
import kotlinx.serialization.Serializable

/**
 * 参数化特效相机存储于 `camera_profile.config_json` 的调色配置（同时驱动取景器实时预览）。
 */
@Serializable
data class EffectConfig(
    /** 预设名称标识（如 `"vintage-film"`）；为空表示纯自定义参数。 */
    val preset: String = "",
    /** 色温偏移（-1..1，正值偏暖）。 */
    val temperature: Float = 0f,
    /** 饱和度倍率（0..2，1 为保持不变）。 */
    val saturation: Float = 1f,
    /** 对比度倍率（0..2，1 为保持不变）。 */
    val contrast: Float = 1f,
    /** 加性亮度偏移（-1..1）。 */
    val brightness: Float = 0f,
    /** 暗角强度（0..1）。 */
    val vignette: Float = 0f,
    /** 胶片颗粒感强度（0..1）。 */
    val grain: Float = 0f,
    /** 褪色/复古混合度（0..1）。 */
    val fade: Float = 0f,
) {
    /** 忽略 [preset] 字段后是否与默认恒等参数一致。 */
    val isIdentity get() = copy(preset = "") == EffectConfig()

    companion object {
        /** 无任何调色效果的默认恒等配置。 */
        val Identity = EffectConfig()

        /** 根据 `config_json` 中的 `preset` 名称展开对应的内置调色参数。 */
        fun forPreset(preset: String): EffectConfig = when (preset) {
            "vintage-film" -> EffectConfig(preset, temperature = 0.25f, saturation = 0.85f, contrast = 1.1f, vignette = 0.35f, grain = 0.3f, fade = 0.25f)
            "bw-cinema" -> EffectConfig(preset, saturation = 0f, contrast = 1.25f, brightness = -0.03f, vignette = 0.45f, grain = 0.35f)
            "warm-portrait" -> EffectConfig(preset, temperature = 0.35f, saturation = 1.1f, contrast = 0.95f, brightness = 0.04f, vignette = 0.12f)
            "retro-ccd" -> EffectConfig(preset, temperature = -0.1f, saturation = 1.3f, contrast = 1.15f, brightness = 0.05f, vignette = 0.2f, grain = 0.15f, fade = 0.1f)
            else -> EffectConfig(preset)
        }

        /** 解析 `config_json`；若仅包含 `{"preset": "..."}` 而无具体数值，则自动展开对应预设参数。 */
        fun parse(json: String): EffectConfig {
            val parsed = runCatching { LumaJson.decodeFromString<EffectConfig>(json) }.getOrDefault(Identity)
            return if (parsed.isIdentity && parsed.preset.isNotEmpty()) forPreset(parsed.preset) else parsed
        }
    }
}
