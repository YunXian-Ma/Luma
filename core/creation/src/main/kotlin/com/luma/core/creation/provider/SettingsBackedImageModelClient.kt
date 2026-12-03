package com.luma.core.creation.provider

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail

/** Creates a short-lived client from the latest saved settings for each generation request. */
class SettingsBackedImageModelClient(
    private val currentSettings: () -> ModelEndpointSettings,
    private val clientFactory: (ModelEndpointSettings) -> ImageModelClient,
) : ImageModelClient {
    override suspend fun generate(request: ImageGenerationRequest): Bitmap {
        val settings = currentSettings()
        if (!settings.isConfigured) fail(LumaError.AI_SERVICE_FAILED)
        return clientFactory(settings).use { it.generate(request) }
    }

    override fun close() = Unit
}
