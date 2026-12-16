package com.luma.core.creation.provider

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.fail

/** 每次发起生成请求时，从最新保存的配置动态创建短生命周期客户端的包装实现。 */
class SettingsBackedImageModelClient(
    private val currentSettings: () -> ModelEndpointSettings,
    private val clientFactory: (ModelEndpointSettings) -> ImageModelClient,
) : ImageModelClient {
    /** 读取当前最新配置；校验通过后创建临时客户端执行请求并在结束后自动关闭。 */
    override suspend fun generate(request: ImageGenerationRequest): Bitmap {
        val settings = currentSettings()
        if (!settings.isConfigured) fail(LumaError.AI_SERVICE_FAILED)
        return clientFactory(settings).use { it.generate(request) }
    }

    /** 本包装器本身不持有长连接资源，无需关闭操作。 */
    override fun close() = Unit
}
