package com.luma.core.creation.provider

import android.graphics.Bitmap

/** 图像生成/编辑请求参数，包含提示词、目标尺寸、参考图 Data URL 及是否缩放到目标尺寸。 */
data class ImageGenerationRequest(
    val prompt: String,
    val width: Int,
    val height: Int,
    val referenceImageDataUrls: List<String> = emptyList(),
    val resizeToTarget: Boolean = true,
)

/** 图像生成/编辑能力接口，与文本模型提供方解耦。 */
interface ImageModelClient : AutoCloseable {
    /** 根据 [request] 生成图像并返回解码后的 [Bitmap]。 */
    suspend fun generate(request: ImageGenerationRequest): Bitmap
}
