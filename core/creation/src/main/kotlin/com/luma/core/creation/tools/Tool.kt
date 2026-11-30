package com.luma.core.creation.tools

import com.luma.core.common.LumaError
import kotlinx.serialization.json.JsonObject

data class ToolContext(val draftKey: String)

sealed interface ToolResult {
    data class Ok(val json: JsonObject) : ToolResult
    data class Failed(val error: LumaError) : ToolResult
}

/** A function the architect may call. [parametersSchema] is a JSON Schema for its arguments. */
interface Tool {
    val name: String
    val description: String
    val parametersSchema: JsonObject
    suspend fun call(args: JsonObject, context: ToolContext): ToolResult
}
