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
import com.luma.core.creation.provider.TextModelClient
import com.luma.core.creation.prompt.Prompts
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.WorkflowJson
import com.luma.core.workflow.WorkflowValidator
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** Turns one user request into a reusable image-generation prompt in a single multimodal call. */
class RemoteCameraArchitect(
    private val client: TextModelClient,
    private val prompts: Prompts,
    private val referenceImages: ReferenceImageDataSource,
) : CameraArchitect {
    override fun design(request: CreationRequest): Flow<CreationEvent> = flow {
        emit(CreationEvent.Thinking(CreationText.Key("creation.thinking.understand")))
        val messages = try {
            listOf(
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

        val response = try {
            client.complete(messages = messages, tools = emptyList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: LumaException) {
            emit(CreationEvent.Failed(e.error))
            return@flow
        } catch (_: Exception) {
            emit(CreationEvent.Failed(LumaError.AI_SERVICE_FAILED))
            return@flow
        }

        val design = try {
            val message = response.message
            if (message.toolCalls.isNotEmpty()) throw LumaException(LumaError.AI_RESPONSE_INVALID)
            val content = message.text ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
            val final = parseResponse(content)
            if (final.type != "final") throw LumaException(LumaError.AI_RESPONSE_INVALID)
            val name = final.name.trim().takeIf(String::isNotEmpty) ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
            val prompt = final.generationPrompt.trim().takeIf(String::isNotEmpty)
                ?: throw LumaException(LumaError.AI_RESPONSE_INVALID)
            val workflow = CameraWorkflow(
                nodes = emptyList(),
                output = "",
                mode = CameraWorkflowMode.AI_CREATIVE,
                generationPrompt = prompt,
            )
            WorkflowValidator.requireValid(workflow, emptySet())
            CameraDesign(name, final.description.trim(), workflow)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LumaException) {
            emit(CreationEvent.Failed(e.error))
            return@flow
        } catch (_: Exception) {
            emit(CreationEvent.Failed(LumaError.AI_RESPONSE_INVALID))
            return@flow
        }
        emit(CreationEvent.Final(design))
    }

    private suspend fun requestMessage(request: CreationRequest): ModelMessage {
        val referenceImage = request.referenceImagePath?.let { referenceImages.dataUrl(it) }
        return ModelMessage(
            role = ModelRole.USER,
            text = request.text,
            imageDataUrls = listOfNotNull(referenceImage),
        )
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
        val name: String,
        val description: String = "",
        val generationPrompt: String,
    )
}
