package com.luma.core.model.work

import kotlinx.serialization.Serializable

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
