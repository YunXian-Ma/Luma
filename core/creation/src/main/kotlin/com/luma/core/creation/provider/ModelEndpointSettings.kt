package com.luma.core.creation.provider

import java.net.URI
import kotlinx.serialization.Serializable

/** 用户配置的图像生成服务地址、凭据与模型。 */
@Serializable
data class ModelEndpointSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val label: String = "",
) {
    fun normalized() = copy(
        baseUrl = baseUrl.trim().trimEnd('/'),
        apiKey = apiKey.trim(),
        model = model.trim(),
        label = label.trim(),
    )

    override fun toString() = "ModelEndpointSettings(model=$model, label=$label)"

    /** Base URL 只接受 HTTP(S) 地址，凭据单独传入。 */
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && model.isNotBlank() && runCatching {
            URI(baseUrl.trim()).let { uri ->
                (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
                    !uri.host.isNullOrBlank() &&
                    (uri.port == -1 || uri.port in 1..65535) &&
                    uri.userInfo == null &&
                    uri.rawQuery == null &&
                    uri.rawFragment == null
            }
        }.getOrDefault(false)
}
