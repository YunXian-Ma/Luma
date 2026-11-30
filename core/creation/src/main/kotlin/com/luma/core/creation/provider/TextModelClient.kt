package com.luma.core.creation.provider

import kotlinx.serialization.json.JsonObject

enum class ModelRole { SYSTEM, USER, ASSISTANT, TOOL }

data class ModelToolCall(val id: String, val name: String, val arguments: String)

data class ModelMessage(
    val role: ModelRole,
    val text: String? = null,
    val imageDataUrls: List<String> = emptyList(),
    val toolCalls: List<ModelToolCall> = emptyList(),
    val toolCallId: String? = null,
    val reasoningContent: String? = null,
)

data class ModelToolDefinition(val name: String, val description: String, val parameters: JsonObject)

data class TextModelResponse(
    val message: ModelMessage,
    val finishReason: String? = null,
)

/** Text/vision chat model contract; provider-specific request and response types stay behind adapters. */
interface TextModelClient : AutoCloseable {
    suspend fun complete(messages: List<ModelMessage>, tools: List<ModelToolDefinition>): TextModelResponse
}
