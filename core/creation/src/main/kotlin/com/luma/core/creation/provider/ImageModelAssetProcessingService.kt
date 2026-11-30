package com.luma.core.creation.provider

import android.graphics.Bitmap
import com.luma.core.creation.tools.AssetProcessingService
import com.luma.core.creation.tools.AssetSpec

/** Uses the configured image capability to produce camera materials without provider-specific coupling. */
class ImageModelAssetProcessingService(
    private val client: ImageModelClient,
) : AssetProcessingService {
    override val adapterKey: String = "image_model"

    override suspend fun generate(spec: AssetSpec, prompt: String): Bitmap = client.generate(
        ImageGenerationRequest(
            prompt = prompt,
            width = spec.width,
            height = spec.height,
        ),
    )
}
