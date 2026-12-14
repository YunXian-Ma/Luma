package com.luma.core.creation.provider

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.common.fail
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import java.net.ConnectException
import java.net.UnknownHostException
import java.io.Closeable
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 适用于在 `extra_body.image` 字段中接收参考图的 JSON 图像生成客户端适配器。
 * 该扩展实现与提供方无关的 [ImageModelClient] 契约保持隔离。
 */
class InlineReferenceImageClient(
    private val settings: ModelEndpointSettings,
    engine: HttpClientEngine? = null,
) : ImageModelClient, Closeable {
    // 图像生成通常耗时较长，设置 30 秒连接超时与 300 秒读写/请求超时
    private val client = HttpClient(engine ?: OkHttp.create()) {
        install(HttpTimeout) {
            connectTimeoutMillis = 30_000
            requestTimeoutMillis = 300_000
            socketTimeoutMillis = 300_000
        }
    }
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 向 `/images/generations` 发送图像生成/编辑请求，解析返回的 Base64 或 URL 图像，
     * 并在需要时按请求的目标宽高进行缩放。
     */
    override suspend fun generate(request: ImageGenerationRequest): Bitmap = try {
        withContext(Dispatchers.IO) {
            // 构造 OpenAI 兼容格式的 JSON 请求体；存在参考图时放入 extra_body.image
            val body = buildJsonObject {
                put("model", settings.model)
                put("prompt", request.prompt)
                put("size", sizeFor(request.width, request.height))
                put("n", 1)
                if (request.referenceImageDataUrls.isEmpty()) {
                    put("response_format", "b64_json")
                } else {
                    put("extra_body", buildJsonObject {
                        put("image", JsonArray(request.referenceImageDataUrls.map(::JsonPrimitive)))
                        put("response_format", "b64_json")
                    })
                }
            }
            // 发送 POST 请求并附带 Bearer Token 鉴权头
            val response = try {
                client.post(settings.baseUrl.trimEnd('/') + "/images/generations") {
                    header(HttpHeaders.Authorization, "Bearer ${settings.apiKey}")
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(body))
                }
            } catch (failure: UnknownHostException) {
                throw RetryableImageRequest(failure)
            } catch (failure: ConnectException) {
                throw RetryableImageRequest(failure)
            }
            if (response.status.value == 429) throw RetryableImageRequest()
            if (response.status.value !in 200..299) {
                val errorSnippet = runCatching { response.bodyAsText().take(300) }.getOrDefault("")
                Log.w("LumaImageClient", "Image API HTTP ${response.status.value}: $errorSnippet")
                fail(LumaError.AI_SERVICE_FAILED)
            }
            val data = json.decodeFromString<ImageResponseBody>(response.bodyAsText()).data.firstOrNull()
                ?: fail(LumaError.AI_SERVICE_FAILED)
            // 优先解码内联 Base64 数据；若仅返回 URL 则二次发起 GET 下载字节
            val bytes = when {
                !data.b64Json.isNullOrBlank() -> Base64.decode(data.b64Json, Base64.DEFAULT)
                !data.url.isNullOrBlank() -> client.get(data.url).bodyAsBytes()
                else -> fail(LumaError.AI_SERVICE_FAILED)
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: fail(LumaError.AI_SERVICE_FAILED)
            if (!request.resizeToTarget || (bitmap.width == request.width && bitmap.height == request.height)) {
                bitmap
            } else {
                // 缩放到目标尺寸后回收原始大尺寸 Bitmap，避免内存峰值过高
                Bitmap.createScaledBitmap(bitmap, request.width, request.height, true).also { scaled ->
                    if (scaled !== bitmap) bitmap.recycle()
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: LumaException) {
        throw e
    } catch (e: Exception) {
        Log.w("LumaImageClient", "Image API request failed: ${e::class.simpleName}: ${e.message}", e)
        fail(LumaError.AI_SERVICE_FAILED)
    }

    /** 关闭底层 Ktor HTTP 客户端。 */
    override fun close() = client.close()

    /** 根据目标宽高比映射为服务端支持的标准尺寸档位（横版/竖版/方形）。 */
    private fun sizeFor(width: Int, height: Int): String {
        val aspect = width.toFloat() / height
        return when {
            aspect > 1.25f -> "1536x1024"
            aspect < 0.9f -> "1024x1536"
            else -> "1024x1024"
        }
    }
}

/** 图像生成接口响应外层结构。 */
@Serializable
private data class ImageResponseBody(val data: List<ImageResponseData> = emptyList())

/** 单条生成结果数据，可能包含 Base64 字符串或图片下载 URL。 */
@Serializable
private data class ImageResponseData(
    @SerialName("b64_json") val b64Json: String? = null,
    val url: String? = null,
)

/** Only failures known to precede acceptance of the generation request. */
class RetryableImageRequest(cause: Throwable? = null) : LumaException(LumaError.AI_SERVICE_FAILED, cause)
