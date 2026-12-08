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
 * JSON image-generation adapter for endpoints that accept reference images in `extra_body.image`.
 * This extension is intentionally isolated from the provider-neutral [ImageModelClient] contract.
 */
class InlineReferenceImageClient(
    private val settings: ModelEndpointSettings,
    engine: HttpClientEngine? = null,
) : ImageModelClient, Closeable {
    private val client = HttpClient(engine ?: OkHttp.create()) {
        install(HttpTimeout) {
            connectTimeoutMillis = 30_000
            requestTimeoutMillis = 300_000
            socketTimeoutMillis = 300_000
        }
    }
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun generate(request: ImageGenerationRequest): Bitmap = try {
        withContext(Dispatchers.IO) {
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
            val response = client.post(settings.baseUrl.trimEnd('/') + "/images/generations") {
                header(HttpHeaders.Authorization, "Bearer ${settings.apiKey}")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(body))
            }
            if (response.status.value !in 200..299) {
                val errorSnippet = runCatching { response.bodyAsText().take(300) }.getOrDefault("")
                Log.w("LumaImageClient", "Image API HTTP ${response.status.value}: $errorSnippet")
                fail(LumaError.AI_SERVICE_FAILED)
            }
            val data = json.decodeFromString<ImageResponseBody>(response.bodyAsText()).data.firstOrNull()
                ?: fail(LumaError.AI_SERVICE_FAILED)
            val bytes = when {
                !data.b64Json.isNullOrBlank() -> Base64.decode(data.b64Json, Base64.DEFAULT)
                !data.url.isNullOrBlank() -> client.get(data.url).bodyAsBytes()
                else -> fail(LumaError.AI_SERVICE_FAILED)
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: fail(LumaError.AI_SERVICE_FAILED)
            if (!request.resizeToTarget || (bitmap.width == request.width && bitmap.height == request.height)) {
                bitmap
            } else {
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

    override fun close() = client.close()

    private fun sizeFor(width: Int, height: Int): String {
        val aspect = width.toFloat() / height
        return when {
            aspect > 1.25f -> "1536x1024"
            aspect < 0.9f -> "1024x1536"
            else -> "1024x1024"
        }
    }
}

@Serializable
private data class ImageResponseBody(val data: List<ImageResponseData> = emptyList())

@Serializable
private data class ImageResponseData(
    @SerialName("b64_json") val b64Json: String? = null,
    val url: String? = null,
)
