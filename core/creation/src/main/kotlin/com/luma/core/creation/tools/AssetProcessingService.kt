package com.luma.core.creation.tools

import android.graphics.Bitmap

/** One way of producing assets: the procedural mock today, an image model or a cloud service later. */
interface AssetProcessingService {
    val adapterKey: String

    /** Renders [spec]; [prompt] is the already-rendered request text from `prompts/asset_generation`. */
    suspend fun generate(spec: AssetSpec, prompt: String): Bitmap
}
