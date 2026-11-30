package com.luma.core.model.work

import kotlinx.serialization.Serializable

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
