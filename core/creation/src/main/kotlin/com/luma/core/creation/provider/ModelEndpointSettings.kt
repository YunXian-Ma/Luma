package com.luma.core.creation.provider

import java.net.URI

/** User-configurable endpoint credentials for an HTTPS image-generation service. */
data class ModelEndpointSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && model.isNotBlank() && runCatching {
            URI(baseUrl.trim()).let { uri ->
                uri.scheme.equals("https", ignoreCase = true) &&
                    !uri.host.isNullOrBlank() &&
                    uri.userInfo == null &&
                    uri.rawQuery == null &&
                    uri.rawFragment == null
            }
        }.getOrDefault(false)
}
