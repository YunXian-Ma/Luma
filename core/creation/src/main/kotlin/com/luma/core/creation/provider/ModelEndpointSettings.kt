package com.luma.core.creation.provider

import java.net.URI

/** 用户可配置的 HTTPS 图像生成服务端点凭据与模型设置。 */
data class ModelEndpointSettings(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    /**
     * 检查配置是否完整且安全：API Key 与模型名非空，且 [baseUrl] 为不含用户信息、查询参数或片段的合法 HTTPS 地址。
     */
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
