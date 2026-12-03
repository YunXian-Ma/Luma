package com.luma.core.creation.provider

import android.graphics.Bitmap

data class ImageGenerationRequest(
    val prompt: String,
    val width: Int,
    val height: Int,
    val referenceImageDataUrls: List<String> = emptyList(),
    val resizeToTarget: Boolean = true,
)

/** Image generation/editing capability, independent from the text-model provider. */
interface ImageModelClient : AutoCloseable {
    suspend fun generate(request: ImageGenerationRequest): Bitmap
}
