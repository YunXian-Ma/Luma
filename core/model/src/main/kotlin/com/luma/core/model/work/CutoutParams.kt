package com.luma.core.model.work

import kotlinx.serialization.Serializable

/** creative_work.parameters_json for portrait cutout works. */
@Serializable
data class CutoutParams(
    val sourceAssetId: Long,
)
