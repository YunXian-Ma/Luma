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
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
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

/** 按模型选择参考图协议，统一处理图片解码、缩放和请求异常。 */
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

    private val isGptImage = settings.model.substringAfterLast('/').let { name ->
        name.startsWith("gpt-image-", ignoreCase = true) || name.startsWith("chatgpt-image-", ignoreCase = true)
    }

    /** 保持工作流约定的图片顺序：用户身份图在前，可选的场景模板在后。 */
    private fun editBody(request: ImageGenerationRequest) = MultiPartFormDataContent(
        formData {
            append("model", settings.model)
            append("prompt", request.prompt)
            append("size", sizeFor(request.width, request.height))
            append("n", "1")
            val images = request.referenceImageDataUrls
            val field = if (images.size == 1) "image" else "image[]"
            images.forEachIndexed { index, url ->
                val type = when (url.substringBefore(',')) {
                    "data:image/jpeg;base64" -> ContentType.Image.JPEG
                    "data:image/png;base64" -> ContentType.Image.PNG
                    else -> fail(LumaError.READ_FAILED)
                }
                val bytes = Base64.decode(url.substringAfter(',', ""), Base64.DEFAULT)
                if (bytes.isEmpty()) fail(LumaError.READ_FAILED)
                val filename = "input-${index + 1}.${type.contentSubtype}"
                append(field, bytes, Headers.build {
                    append(HttpHeaders.ContentType, type.toString())
                    append(HttpHeaders.ContentDisposition, "filename=\"$filename\"")
                })
            }
        },
    )

    private fun generationBody(request: ImageGenerationRequest): String {
        val body = buildJsonObject {
            put("model", settings.model)
            put("prompt", request.prompt)
            put("size", sizeFor(request.width, request.height))
            put("n", 1)
            if (request.referenceImageDataUrls.isNotEmpty()) {
                put("extra_body", buildJsonObject {
                    put("image", JsonArray(request.referenceImageDataUrls.map(::JsonPrimitive)))
                    put("response_format", "b64_json")
                })
            } else if (!isGptImage) {
                put("response_format", "b64_json")
            }
        }
        return json.encodeToString(body)
    }

    override suspend fun generate(request: ImageGenerationRequest): Bitmap = try {
        withContext(Dispatchers.IO) {
            val editing = isGptImage && request.referenceImageDataUrls.isNotEmpty()
            val path = if (editing) "/images/edits" else "/images/generations"
            val response = try {
                client.post(settings.baseUrl.trimEnd('/') + path) {
                    header(HttpHeaders.Authorization, "Bearer ${settings.apiKey}")
                    if (editing) {
                        setBody(editBody(request))
                    } else {
                        contentType(ContentType.Application.Json)
                        setBody(generationBody(request))
                    }
                }
            } catch (failure: UnknownHostException) {
                throw RetryableImageRequest(failure)
            } catch (failure: ConnectException) {
                throw RetryableImageRequest(failure)
            }
            if (response.status.value == 429) throw RetryableImageRequest()
            if (response.status.value !in 200..299) {
                Log.w("LumaImageClient", "$path HTTP ${response.status.value}, images=${request.referenceImageDataUrls.size}")
                if (editing && response.status.value in setOf(404, 405, 415, 501)) {
                    fail(LumaError.AI_EDIT_UNAVAILABLE)
                }
                fail(LumaError.AI_SERVICE_FAILED)
            }
            val data = json.decodeFromString<ImageResponseBody>(response.bodyAsText()).data.firstOrNull()
                ?: fail(LumaError.AI_SERVICE_FAILED)
            // 优先解码内联 Base64 数据；若仅返回 URL 则二次发起 GET 下载字节
            val bytes = when {
                !data.b64Json.isNullOrBlank() -> Base64.decode(data.b64Json, Base64.DEFAULT)
                !data.url.isNullOrBlank() -> {
                    // HTTPS 服务返回的图片也必须通过 HTTPS 获取。
                    if (settings.baseUrl.startsWith("https://", ignoreCase = true) &&
                        !data.url.startsWith("https://", ignoreCase = true)
                    ) fail(LumaError.AI_RESPONSE_INVALID)
                    client.get(data.url).bodyAsBytes()
                }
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
