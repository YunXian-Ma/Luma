package com.luma.core.creation.tools

import com.luma.core.model.camera.AssetKind
import kotlinx.serialization.Serializable

/** What the architect asks an asset adapter to make; also the parameters of the generate_asset tool. */
@Serializable
data class AssetSpec(
    val kind: AssetKind,
    val style: String,
    val description: String,
    val width: Int = 1024,
    val height: Int = 1024,
    val referenceAssetId: Long? = null,
)
