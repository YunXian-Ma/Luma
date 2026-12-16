package com.luma.core.creation.provider

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OpenAiCompatibleClientsTest {
    @Test
    fun imageClientRequestsBase64AndReturnsRequestedDimensions() = runBlocking {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val png = ByteArray(0).let {
            val output = java.io.ByteArrayOutputStream()
            source.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        source.recycle()
        val encoded = Base64.encodeToString(png, Base64.NO_WRAP)
        var body = ""
        val engine = MockEngine { request ->
            assertEquals("/v1/images/generations", request.url.encodedPath)
            assertEquals("Bearer image-token", request.headers[HttpHeaders.Authorization])
            body = requestBody(request.body)
            respond(
                """{"created":1,"data":[{"b64_json":"$encoded"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = InlineReferenceImageClient(
            ModelEndpointSettings("https://mock.provider/v1", "image-token", "image-model"),
            engine,
        )
        val bitmap = client.generate(
            ImageGenerationRequest(
                prompt = "sakura on a black background",
                width = 64,
                height = 32,
            ),
        )
        val requestJson = Json.parseToJsonElement(body).jsonObject
        assertEquals("image-model", requestJson.getValue("model").jsonPrimitive.content)
        assertEquals("b64_json", requestJson.getValue("response_format").jsonPrimitive.content)
        assertEquals("1536x1024", requestJson.getValue("size").jsonPrimitive.content)
        assertEquals(64, bitmap.width)
        assertEquals(32, bitmap.height)
        bitmap.recycle()
        client.close()
    }

    @Test
    fun imageClientUsesPortraitSizeForFourByFiveGrid() = runBlocking {
        var body = ""
        val engine = MockEngine { request ->
            body = requestBody(request.body)
            respond(
                """{"created":1,"data":[{"b64_json":"${Base64.encodeToString(testPng(), Base64.NO_WRAP)}"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = InlineReferenceImageClient(ModelEndpointSettings("https://mock.provider/v1", "token", "image-model"), engine)

        val output = client.generate(
            ImageGenerationRequest(
                prompt = "twenty-frame animation",
                width = 1229,
                height = 1536,
                referenceImageDataUrls = listOf("data:image/jpeg;base64,photo"),
            ),
        )

        val requestJson = Json.parseToJsonElement(body).jsonObject
        assertEquals("1024x1536", requestJson.getValue("size").jsonPrimitive.content)
        output.recycle()
        client.close()
    }

    @Test
    fun imageClientIncludesReferenceImagesInTheCompatibleExtensionField() = runBlocking {
        var body = ""
        val engine = MockEngine { request ->
            body = requestBody(request.body)
            respond(
                """{"created":1,"data":[{"b64_json":"${Base64.encodeToString(testPng(), Base64.NO_WRAP)}"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = InlineReferenceImageClient(ModelEndpointSettings("https://mock.provider/v1", "token", "image-model"), engine)

        val output = client.generate(
            ImageGenerationRequest(
                prompt = "apply this look",
                width = 64,
                height = 64,
                referenceImageDataUrls = listOf("data:image/jpeg;base64,photo", "data:image/png;base64,asset"),
            ),
        )

        val requestJson = Json.parseToJsonElement(body).jsonObject
        val extra = requestJson.getValue("extra_body").jsonObject
        assertEquals(
            listOf("data:image/jpeg;base64,photo", "data:image/png;base64,asset"),
            extra.getValue("image").jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals("b64_json", extra.getValue("response_format").jsonPrimitive.content)
        output.recycle()
        client.close()
    }

    @Test
    fun imageClientMapsTransportFailuresToAnExplicitServiceError() = runBlocking {
        val engine = MockEngine { throw java.io.IOException("offline") }
        val client = InlineReferenceImageClient(
            ModelEndpointSettings("https://mock.provider/v1", "image-token", "image-model"),
            engine,
        )

        try {
            client.generate(ImageGenerationRequest("prompt", 64, 64))
            fail("Expected the unavailable service to fail")
        } catch (error: LumaException) {
            assertEquals(LumaError.AI_SERVICE_FAILED, error.error)
        } finally {
            client.close()
        }
    }

    @Test
    fun generationRetriesOnlyWhenSubmissionWasRejectedOrCouldNotConnect() = runBlocking {
        val engines = listOf(
            MockEngine { respond("", HttpStatusCode.TooManyRequests) } to true,
            MockEngine { throw java.net.ConnectException("refused") } to true,
            MockEngine { throw java.net.SocketTimeoutException("unknown submission status") } to false,
            MockEngine { respond("", HttpStatusCode.BadRequest) } to false,
        )
        for ((engine, retryable) in engines) {
            InlineReferenceImageClient(ModelEndpointSettings("https://example.org", "key", "model"), engine).use { client ->
                val error = runCatching { client.generate(ImageGenerationRequest("prompt", 64, 64)) }.exceptionOrNull()
                assertTrue(error is LumaException)
                assertEquals(retryable, error is RetryableImageRequest)
            }
        }
    }

    private fun requestBody(body: OutgoingContent): String = when (body) {
        is OutgoingContent.ByteArrayContent -> body.bytes().decodeToString()
        is OutgoingContent.ReadChannelContent -> error("Unexpected streaming request")
        else -> error("Unexpected request body: ${body::class.simpleName}")
    }

    private fun testPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        return java.io.ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            output.toByteArray()
        }
    }
}
