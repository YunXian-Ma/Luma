package com.luma.core.model.work

import kotlinx.serialization.Serializable

/** creative_work.parameters_json for image split works; enough to restore the cut lines on re-edit. */
@Serializable
data class SplitParams(
    val sourceAssetId: Long,
    val rows: Int = 3,
    val columns: Int = 3,
    /** Relative row heights (normalised on use); empty = equal. */
    val rowWeights: List<Float> = emptyList(),
    val columnWeights: List<Float> = emptyList(),
    /** Crop the source (or a video's first frame) to its centre square before splitting. */
    val square: Boolean = false,
)
