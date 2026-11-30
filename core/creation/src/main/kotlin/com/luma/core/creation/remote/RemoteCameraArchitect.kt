package com.luma.core.creation.remote

import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.creation.architect.CameraArchitect
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.creation.architect.CreationText
import com.luma.core.creation.provider.ModelMessage
import com.luma.core.creation.provider.ModelRole
import com.luma.core.creation.provider.ModelToolDefinition
import com.luma.core.creation.provider.TextModelClient
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import com.luma.core.creation.tools.ToolRegistry
import com.luma.core.creation.tools.ToolResult
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.WorkflowJson
import com.luma.core.workflow.WorkflowValidator
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_TOOL_TURNS = 8

/** Runs a bounded OpenAI-compatible function-calling loop and validates the model's final workflow. */
class RemoteCameraArchitect(
    private val client: TextModelClient,
    private val prompts: Prompts,
    private val referenceImages: ReferenceImageDataSource,
) : CameraArchitect {
    override fun design(request: CreationRequest, dispatcher: ToolDispatcher, context: ToolContext): Flow<CreationEvent> = flow {
        emit(CreationEvent.Thinking(CreationText.Key("creation.thinking.understand")))
        val definitions = dispatcher.definitions()
        val messages = try {
            mutableListOf(
                ModelMessage(role = ModelRole.SYSTEM, text = prompts.architectSystem(request.locale)),
                requestMessage(request),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: LumaException) {
            emit(CreationEvent.Failed(e.error))
            return@flow
        } catch (_: Exception) {
            emit(CreationEvent.Failed(LumaError.AI_SERVICE_FAILED))
            return@flow
        }
        val knownAssets = mutableSetOf<Long>()
        repeat(MAX_TOOL_TURNS) {
            val response = try {
                client.complete(
                    messages = messages,
                    tools = definitions.map { ModelToolDefinition(it.name, it.description, it.parametersSchema) },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: LumaException) {
                emit(CreationEvent.Failed(e.error))
                return@flow
            } catch (_: Exception) {
                emit(CreationEvent.Failed(LumaError.AI_SERVICE_FAILED))
                return@flow
            }
            val assistant = response.message
            if (assistant.toolCalls.isNotEmpty()) {
                messages += assistant
                for (call in assistant.toolCalls) {
                    emit(CreationEvent.ToolCalled(call.id, call.name, call.arguments))
                    val result = dispatcher.dispatch(call.name, call.arguments, context)
                    emit(CreationEvent.ToolFinished(call.id, call.name, result))
                    collectAssetIds(result, knownAssets)
                    messages += ModelMessage(
                        role = ModelRole.TOOL,
                        text = result.asJsonText(),
                        toolCallId = call.id,
                    )
                }
                return@repeat
            }

            val event = try {
                val content = assistant.text ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
                val final = parseResponse(content)
                when (final.type) {
                    "question" -> {
                        val text = final.text?.takeIf(String::isNotBlank) ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
                        CreationEvent.Question(CreationText.Literal(text), final.choices.map(CreationText::Literal))
                    }
                    "final" -> {
                        val name = final.name?.trim()?.takeIf(String::isNotEmpty) ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
                        val description = final.description?.trim().orEmpty()
                        val workflow = final.workflow ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
                        WorkflowValidator.requireValid(workflow, knownAssets)
                        CreationEvent.Final(CameraDesign(name, description, workflow))
                    }
                    else -> throw LumaException(LumaError.AI_RESPONSE_INVALID)
                }
            } catch (e: LumaException) {
                emit(CreationEvent.Failed(e.error))
                return@flow
            } catch (_: Exception) {
                emit(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID))
                return@flow
            }
            emit(event)
            return@flow
        }
        emit(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID))
    }

    private suspend fun requestMessage(request: CreationRequest): ModelMessage {
        val answers = request.answers.joinToString("\n") { "- $it" }
        val text = buildString {
            appendLine(request.text)
            if (answers.isNotEmpty()) {
                appendLine()
                appendLine("Clarification answers:")
                append(answers)
            }
        }
        val imageDataUrl = request.referenceImagePath?.let { referenceImages.dataUrl(it) }
        return ModelMessage(
            role = ModelRole.USER,
            text = text,
            imageDataUrls = listOfNotNull(imageDataUrl),
        )
    }

    private fun collectAssetIds(result: ToolResult, known: MutableSet<Long>) {
        val json = (result as? ToolResult.Ok)?.json ?: return
        json["assetId"]?.jsonPrimitive?.content?.toLongOrNull()?.let(known::add)
        json["assets"]?.jsonArray?.forEach { asset ->
            asset.jsonObject["assetId"]?.jsonPrimitive?.content?.toLongOrNull()?.let(known::add)
        }
    }

    private fun ToolResult.asJsonText(): String = when (this) {
        is ToolResult.Ok -> json.toString()
        is ToolResult.Failed -> """{"error":"${error.name}"}"""
    }

    private fun parseResponse(content: String): ArchitectResponse {
        val clean = content.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        return try {
            WorkflowJson.decodeFromString(ArchitectResponse.serializer(), clean)
        } catch (_: SerializationException) {
            throw LumaException(LumaError.AI_RESPONSE_INVALID)
        }
    }

    @Serializable
    private data class ArchitectResponse(
        val type: String,
        val name: String? = null,
        val description: String? = null,
        val workflow: CameraWorkflow? = null,
        val text: String? = null,
        val choices: List<String> = emptyList(),
    )
}
