package com.luma.core.creation.remote

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.creation.provider.ModelMessage
import com.luma.core.creation.provider.ModelRole
import com.luma.core.creation.provider.ModelToolCall
import com.luma.core.creation.provider.ModelToolDefinition
import com.luma.core.creation.provider.TextModelClient
import com.luma.core.creation.provider.TextModelResponse
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.creation.prompt.FilePromptSource
import com.luma.core.creation.prompt.Prompts
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCameraArchitectTest {
    @Test
    fun savesGenerationPromptFromOneMultimodalTextRequest() = runBlocking {
        val prompt = "Preserve the subject and add warm beach sunset light."
        val client = QueueTextModelClient(
            TextModelResponse(
                message = ModelMessage(
                    role = ModelRole.ASSISTANT,
                    text = """{"type":"final","name":"Beach Dream","description":"Warm coastal portraits","generationPrompt":"$prompt"}""",
                ),
            ),
        )
        val architect = RemoteCameraArchitect(
            client,
            Prompts(FilePromptSource()),
            ReferenceImageDataSource { "data:image/jpeg;base64,reference" },
        )

        val events = architect.design(
            CreationRequest("A warm beach camera", "en", referenceImagePath = "reference.jpg"),
        ).toList()

        val design = (events.last() as CreationEvent.Final).design
        assertEquals("Beach Dream", design.name)
        assertEquals(CameraWorkflowMode.AI_CREATIVE, design.workflow.mode)
        assertEquals(prompt, design.workflow.generationPrompt)
        assertTrue(design.workflow.nodes.isEmpty())
        assertEquals(1, client.requests.size)
        assertTrue(client.requests.single().any { it.imageDataUrls == listOf("data:image/jpeg;base64,reference") })
        assertTrue(client.toolDefinitionsByCall.single().isEmpty())
    }

    @Test
    fun rejectsToolCallsWithoutStartingAnotherModelTurn() = runBlocking {
        val client = QueueTextModelClient(
            TextModelResponse(
                message = ModelMessage(
                    role = ModelRole.ASSISTANT,
                    toolCalls = listOf(ModelToolCall("call-1", "generate_asset", """{"kind":"background"}""")),
                ),
            ),
            TextModelResponse(
                message = ModelMessage(
                    role = ModelRole.ASSISTANT,
                    text = """{"type":"final","name":"Beach Dream","description":"Coastal portraits","generationPrompt":"Golden sunset"}""",
                ),
            ),
        )

        val events = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE)
            .design(CreationRequest("Beach camera", "en"))
            .toList()

        assertEquals(1, client.requests.size)
        assertEquals(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID), events.last())
    }

    @Test
    fun malformedPromptResponseEmitsAiResponseError() = runBlocking {
        val client = QueueTextModelClient(TextModelResponse(message = ModelMessage(ModelRole.ASSISTANT, text = "not json")))

        val events = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE)
            .design(CreationRequest("camera", "en"))
            .toList()

        assertEquals(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID), events.last())
        assertEquals(1, client.requests.size)
    }

    @Test
    fun blankGenerationPromptEmitsAiResponseError() = runBlocking {
        val client = QueueTextModelClient(
            TextModelResponse(
                message = ModelMessage(
                    ModelRole.ASSISTANT,
                    text = """{"type":"final","name":"Beach Dream","description":"Coastal portraits","generationPrompt":"  "}""",
                ),
            ),
        )

        val events = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE)
            .design(CreationRequest("camera", "en"))
            .toList()

        assertEquals(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID), events.last())
        assertEquals(1, client.requests.size)
    }

    @Test
    fun doesNotConvertCollectorFailuresIntoModelErrors() = runBlocking {
        val client = QueueTextModelClient(
            TextModelResponse(
                message = ModelMessage(
                    role = ModelRole.ASSISTANT,
                    text = """{"type":"final","name":"Beach Dream","description":"Coastal portraits","generationPrompt":"Golden sunset"}""",
                ),
            ),
        )
        val architect = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE)

        try {
            architect.design(CreationRequest("camera", "en")).collect {
                throw IllegalStateException("collector failure")
            }
            throw AssertionError("Expected the collector failure")
        } catch (error: IllegalStateException) {
            assertEquals("collector failure", error.message)
        }
    }
}

private class QueueTextModelClient(vararg responses: TextModelResponse) : TextModelClient {
    private val queued = ArrayDeque(responses.toList())
    val requests = mutableListOf<List<ModelMessage>>()
    val toolDefinitionsByCall = mutableListOf<List<ModelToolDefinition>>()

    override suspend fun complete(
        messages: List<ModelMessage>,
        tools: List<ModelToolDefinition>,
    ): TextModelResponse {
        requests += messages
        toolDefinitionsByCall += tools
        return queued.removeFirst()
    }

    override fun close() = Unit
}

private val NO_REFERENCE_IMAGE = ReferenceImageDataSource { error("No reference image expected in this test") }
