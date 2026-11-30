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
import com.luma.core.creation.remote.ReferenceImageDataSource
import com.luma.core.creation.prompt.FilePromptSource
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.tools.Tool
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import com.luma.core.creation.tools.ToolRegistry
import com.luma.core.creation.tools.ToolResult
import com.luma.core.model.camera.EffectConfig
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.GradeNode
import com.luma.core.workflow.PHOTO
import com.luma.core.workflow.WorkflowValidator
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCameraArchitectTest {
    private val workflow = CameraWorkflow(
        nodes = listOf(GradeNode("grade", listOf(PHOTO), EffectConfig.Identity)),
        output = "grade",
    )

    @Test
    fun returnsValidatedFinalDesignFromTheModel() = runBlocking {
        val client = QueueTextModelClient(
            TextModelResponse(
                message = ModelMessage(
                    role = ModelRole.ASSISTANT,
                    text = """{"type":"final","name":"Agnes photo","description":"Soft colors","workflow":{"version":1,"nodes":[{"type":"grade","id":"grade","inputs":["photo"],"effect":{}}],"output":"grade"}}""",
                ),
            ),
        )
        val events = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE).design(
            CreationRequest("warm photo camera", "en"),
            ToolDispatcher(ToolRegistry(emptyList())),
            ToolContext("draft"),
        ).toList()

        assertTrue(events.last() is CreationEvent.Final)
        assertEquals("Agnes photo", (events.last() as CreationEvent.Final).design.name)
        assertTrue(WorkflowValidator.validate((events.last() as CreationEvent.Final).design.workflow, emptySet()).isEmpty())
    }

    @Test
    fun dispatchesModelToolCallAndReturnsToolResultInFollowupMessage() = runBlocking {
        val tool = object : Tool {
            override val name = "generate_asset"
            override val description = "Generate a material"
            override val parametersSchema = buildJsonObject { put("type", "object") }
            override suspend fun call(args: kotlinx.serialization.json.JsonObject, context: ToolContext) =
                ToolResult.Ok(buildJsonObject { put("assetId", 42) })
        }
        val client = QueueTextModelClient(
            TextModelResponse(message = ModelMessage(
                role = ModelRole.ASSISTANT,
                reasoningContent = "kept between turns",
                toolCalls = listOf(ModelToolCall("call-1", "generate_asset", """{"kind":"background"}""")),
            )),
            TextModelResponse(message = ModelMessage(
                role = ModelRole.ASSISTANT,
                text = """{"type":"final","name":"Agnes photo","description":"Soft colors","workflow":{"version":1,"nodes":[{"type":"grade","id":"grade","inputs":["photo"],"effect":{}}],"output":"grade"}}""",
            )),
        )
        val events = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE).design(
            CreationRequest("warm photo camera", "en"),
            ToolDispatcher(ToolRegistry(listOf(tool))),
            ToolContext("draft"),
        ).toList()

        assertTrue(events.any { it is CreationEvent.ToolCalled && it.callId == "call-1" })
        assertTrue(events.any { it is CreationEvent.ToolFinished && it.callId == "call-1" })
        assertTrue(client.requests[1].any { it.reasoningContent == "kept between turns" })
        assertTrue(client.requests[1].any { it.role == ModelRole.TOOL && it.toolCallId == "call-1" })
    }

    @Test
    fun malformedFinalResponseEmitsAiResponseError() = runBlocking {
        val client = QueueTextModelClient(TextModelResponse(message = ModelMessage(ModelRole.ASSISTANT, text = "not json")))
        val events = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE).design(
            CreationRequest("camera", "en"),
            ToolDispatcher(ToolRegistry(emptyList())),
            ToolContext("draft"),
        ).toList()
        assertEquals(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID), events.last())
    }

    @Test
    fun doesNotConvertCollectorFailuresIntoModelErrors() = runBlocking {
        val client = QueueTextModelClient(
            TextModelResponse(message = ModelMessage(
                role = ModelRole.ASSISTANT,
                text = """{"type":"question","text":"Pick a style","choices":["Soft"]}""",
            )),
        )
        val architect = RemoteCameraArchitect(client, Prompts(FilePromptSource()), NO_REFERENCE_IMAGE)

        try {
            architect.design(
                CreationRequest("camera", "en"),
                ToolDispatcher(ToolRegistry(emptyList())),
                ToolContext("draft"),
            ).collect { throw IllegalStateException("collector failure") }
            throw AssertionError("Expected the collector failure")
        } catch (error: IllegalStateException) {
            assertEquals("collector failure", error.message)
        }
    }
}

private class QueueTextModelClient(vararg responses: TextModelResponse) : TextModelClient {
    private val queued = ArrayDeque(responses.toList())
    val requests = mutableListOf<List<ModelMessage>>()

    override suspend fun complete(
        messages: List<ModelMessage>,
        tools: List<ModelToolDefinition>,
    ): TextModelResponse {
        requests += messages
        return queued.removeFirst()
    }

    override fun close() = Unit
}

private val NO_REFERENCE_IMAGE = ReferenceImageDataSource { error("No reference image expected in this test") }
