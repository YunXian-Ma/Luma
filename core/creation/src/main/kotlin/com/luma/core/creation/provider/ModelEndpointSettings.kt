package com.luma.core.creation.provider

/** Separate endpoints allow the text and image capabilities to be hosted by different providers. */
class ModelEndpointSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && apiKey.isNotBlank() && model.isNotBlank()
}
