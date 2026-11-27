package com.luma.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val LumaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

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

/** creative_work.parameters_json for image split works; enough to restore the cut lines on re-edit. */
@Serializable
data class SplitParams(
    val sourceAssetId: Long,
    val rows: Int = 3,
    val columns: Int = 3,
    /** Relative row heights (normalised on use); empty = equal. */
    val rowWeights: List<Float> = emptyList(),
    val columnWeights: List<Float> = emptyList(),
)

@Serializable
data class GifParams(
    val sourceAssetIds: List<Long>,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val speed: Float = 1f,
    val loop: Boolean = true,
    val fps: Int = 10,
    val maxSide: Int = 480,
    /** "gif" or "mp4" (mp4 keeps the source video). */
    val format: String = "gif",
)

@Serializable
data class FrameParams(
    val sourceAssetId: Long,
    /** "interval", "timepoints" or "sequence". */
    val mode: String = "interval",
    val intervalMs: Long = 1000,
    val timesMs: List<Long> = emptyList(),
    val count: Int = 8,
    val startMs: Long = 0,
    val endMs: Long = 0,
)

object Limits {
    const val MAX_CUSTOM_CAMERAS = 8
    const val CAMERA_NAME_MAX = 18
    const val PROMPT_MAX = 120
}
