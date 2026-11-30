package com.luma.core.creation.provider

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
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
    fun chatClientUsesEndpointModelAuthAndToolSchema() = runBlocking {
        var body = ""
        val engine = MockEngine { request ->
            assertEquals("mock.provider", request.url.host)
            assertEquals("/custom/v1/chat/completions", request.url.encodedPath)
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("Bearer local-test-token", request.headers[HttpHeaders.Authorization])
            body = requestBody(request.body)
            respond(
                """{"id":"chat1","created":1,"model":"text-model","choices":[{"index":0,"message":{"role":"assistant","content":"ok"},"finish_reason":"stop"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = OpenAiCompatibleChatClient(
            ModelEndpointSettings("https://mock.provider/custom/v1", "local-test-token", "text-model"),
            engine,
        )
        val response = client.complete(
            messages = listOf(ModelMessage(ModelRole.USER, text = "design this camera")),
            tools = listOf(ModelToolDefinition("generate_asset", "Generate image", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject { put("kind", buildJsonObject { put("type", "string") }) })
            })),
        )

        assertEquals("ok", response.message.text)
        val requestJson = Json.parseToJsonElement(body).jsonObject
        assertEquals("text-model", requestJson.getValue("model").jsonPrimitive.content)
        assertEquals("generate_asset", requestJson.getValue("tools").jsonArray[0].jsonObject
            .getValue("function").jsonObject.getValue("name").jsonPrimitive.content)
        client.close()
    }

    @Test
    fun chatClientReturnsReasoningAndFunctionCallsWithoutLosingTheirIds() = runBlocking {
        val engine = MockEngine {
            respond(
                """{"id":"chat1","created":1,"model":"text-model","choices":[{"index":0,"message":{"role":"assistant","content":null,"reasoning_content":"private reasoning","tool_calls":[{"id":"call-7","type":"function","function":{"name":"generate_asset","arguments":"{\"kind\":\"background\"}"}}]},"finish_reason":"tool_calls"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = OpenAiCompatibleChatClient(ModelEndpointSettings("https://mock.provider/v1", "token", "text-model"), engine)
        val response = client.complete(listOf(ModelMessage(ModelRole.USER, text = "make a background")), emptyList())
        val call = response.message.toolCalls.single()

        assertEquals("private reasoning", response.message.reasoningContent)
        assertEquals("call-7", call.id)
        assertEquals("generate_asset", call.name)
        assertEquals("""{"kind":"background"}""", call.arguments)
        client.close()
    }

    @Test
    fun chatClientSendsReasoningAndToolIdsOnTheNextTurn() = runBlocking {
        var body = ""
        val engine = MockEngine { request ->
            body = requestBody(request.body)
            respond(
                """{"id":"chat2","created":1,"model":"text-model","choices":[{"index":0,"message":{"role":"assistant","content":"done"},"finish_reason":"stop"}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = OpenAiCompatibleChatClient(ModelEndpointSettings("https://mock.provider/v1", "token", "text-model"), engine)

        client.complete(
            listOf(
                ModelMessage(
                    role = ModelRole.ASSISTANT,
                    toolCalls = listOf(ModelToolCall("call-9", "generate_asset", """{"kind":"background"}""")),
                    reasoningContent = "continue with this intent",
                ),
                ModelMessage(role = ModelRole.TOOL, text = """{"assetId":9}""", toolCallId = "call-9"),
            ),
            emptyList(),
        )

        val messages = Json.parseToJsonElement(body).jsonObject.getValue("messages").jsonArray
        val assistant = messages[0].jsonObject
        val toolCall = assistant.getValue("tool_calls").jsonArray.single().jsonObject
        assertEquals("continue with this intent", assistant.getValue("reasoning_content").jsonPrimitive.content)
        assertEquals("call-9", toolCall.getValue("id").jsonPrimitive.content)
        assertEquals("call-9", messages[1].jsonObject.getValue("tool_call_id").jsonPrimitive.content)
        client.close()
    }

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
