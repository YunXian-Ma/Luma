package com.luma.core.creation.provider

import com.aallam.openai.api.chat.ChatCompletionRequest
import com.aallam.openai.api.chat.ChatMessage
import com.aallam.openai.api.chat.ChatRole
import com.aallam.openai.api.chat.FunctionCall
import com.aallam.openai.api.chat.ImagePart
import com.aallam.openai.api.chat.TextPart
import com.aallam.openai.api.chat.Tool
import com.aallam.openai.api.chat.ToolCall
import com.aallam.openai.api.chat.ToolChoice
import com.aallam.openai.api.chat.ToolId
import com.aallam.openai.api.core.Parameters
import com.aallam.openai.api.logging.LogLevel
import com.aallam.openai.api.model.ModelId
import com.aallam.openai.client.LoggingConfig
import com.aallam.openai.client.OpenAI
import com.aallam.openai.client.OpenAIConfig
import com.aallam.openai.client.OpenAIHost
import com.aallam.openai.client.RetryStrategy
import io.ktor.client.engine.HttpClientEngine

/** OpenAI-compatible chat-completions adapter used by interchangeable text-model endpoints. */
class OpenAiCompatibleChatClient(
    private val settings: ModelEndpointSettings,
    engine: HttpClientEngine? = null,
) : TextModelClient {
    private val client = OpenAI(
        OpenAIConfig(
            token = settings.apiKey,
            host = OpenAIHost(baseUrl = settings.baseUrl.trimEnd('/') + "/"),
            logging = LoggingConfig(logLevel = LogLevel.None),
            retry = RetryStrategy(maxRetries = 1),
            engine = engine,
        ),
    )

    override suspend fun complete(messages: List<ModelMessage>, tools: List<ModelToolDefinition>): TextModelResponse {
        val request = ChatCompletionRequest(
            model = ModelId(settings.model),
            messages = messages.map(::toOpenAiMessage),
            tools = tools.map { definition ->
                Tool.function(
                    name = definition.name,
                    description = definition.description,
                    parameters = Parameters(definition.parameters),
                )
            }.ifEmpty { null },
            toolChoice = if (tools.isEmpty()) ToolChoice.None else ToolChoice.Auto,
            maxCompletionTokens = MAX_COMPLETION_TOKENS,
        )
        val completion = client.chatCompletion(request)
        val choice = completion.choices.firstOrNull()
        val message = choice?.message
            ?: error("Text model returned no choices")
        val toolCalls = message.toolCalls.orEmpty().mapNotNull { call ->
            val function = call as? ToolCall.Function ?: return@mapNotNull null
            ModelToolCall(
                id = function.id.id,
                name = function.function.name,
                arguments = function.function.arguments,
            )
        }
        val text = (message.messageContent as? com.aallam.openai.api.chat.TextContent)?.content
        return TextModelResponse(
            message = ModelMessage(
                role = ModelRole.ASSISTANT,
                text = text,
                toolCalls = toolCalls,
                reasoningContent = message.reasoningContent,
            ),
            finishReason = choice.finishReason?.value,
        )
    }

    override fun close() = client.close()

    private fun toOpenAiMessage(message: ModelMessage): ChatMessage {
        val role = when (message.role) {
            ModelRole.SYSTEM -> ChatRole.System
            ModelRole.USER -> ChatRole.User
            ModelRole.ASSISTANT -> ChatRole.Assistant
            ModelRole.TOOL -> ChatRole.Tool
        }
        val toolCalls = message.toolCalls.map { call ->
            ToolCall.Function(ToolId(call.id), FunctionCall(nameOrNull = call.name, argumentsOrNull = call.arguments))
        }.ifEmpty { null }
        val imageParts = message.imageDataUrls.map { ImagePart(url = it, detail = "high") }
        val content = if (imageParts.isEmpty()) {
            ChatMessage(role = role, content = message.text, toolCalls = toolCalls, toolCallId = message.toolCallId?.let(::ToolId), reasoningContent = message.reasoningContent)
        } else {
            ChatMessage(
                role = role,
                content = listOfNotNull(message.text?.let(::TextPart)) + imageParts,
                toolCalls = toolCalls,
                toolCallId = message.toolCallId?.let(::ToolId),
                reasoningContent = message.reasoningContent,
            )
        }
        return content
    }

    private companion object {
        const val MAX_COMPLETION_TOKENS = 3000
    }
}
