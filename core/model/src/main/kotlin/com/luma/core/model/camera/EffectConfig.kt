package com.luma.core.model.camera

import com.luma.core.model.LumaJson
import kotlinx.serialization.Serializable

/** camera_profile.config_json for parameter effect cameras (also used by the live preview). */
@Serializable
data class EffectConfig(
    val preset: String = "",
    /** -1..1, positive = warmer. */
    val temperature: Float = 0f,
    /** 0..2, 1 = unchanged. */
    val saturation: Float = 1f,
    /** 0..2, 1 = unchanged. */
    val contrast: Float = 1f,
    /** -1..1 additive brightness. */
    val brightness: Float = 0f,
    /** 0..1 */
    val vignette: Float = 0f,
    /** 0..1 */
    val grain: Float = 0f,
    /** 0..1 fade / vintage mix. */
    val fade: Float = 0f,
) {
    val isIdentity get() = copy(preset = "") == EffectConfig()

    companion object {
        val Identity = EffectConfig()

        /** Built-in presets keyed by config_json "preset" value. */
        fun forPreset(preset: String): EffectConfig = when (preset) {
            "vintage-film" -> EffectConfig(preset, temperature = 0.25f, saturation = 0.85f, contrast = 1.1f, vignette = 0.35f, grain = 0.3f, fade = 0.25f)
            "bw-cinema" -> EffectConfig(preset, saturation = 0f, contrast = 1.25f, brightness = -0.03f, vignette = 0.45f, grain = 0.35f)
            "warm-portrait" -> EffectConfig(preset, temperature = 0.35f, saturation = 1.1f, contrast = 0.95f, brightness = 0.04f, vignette = 0.12f)
            "retro-ccd" -> EffectConfig(preset, temperature = -0.1f, saturation = 1.3f, contrast = 1.15f, brightness = 0.05f, vignette = 0.2f, grain = 0.15f, fade = 0.1f)
            else -> EffectConfig(preset)
        }

        /** Parses config_json; a bare {"preset": "..."} expands to that preset's parameters. */
        fun parse(json: String): EffectConfig {
            val parsed = runCatching { LumaJson.decodeFromString<EffectConfig>(json) }.getOrDefault(Identity)
            return if (parsed.isIdentity && parsed.preset.isNotEmpty()) forPreset(parsed.preset) else parsed
        }
    }
}
