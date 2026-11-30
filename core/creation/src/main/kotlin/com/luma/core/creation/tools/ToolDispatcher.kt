package com.luma.core.creation.tools

import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.cancellation.CancellationException

/** Turns the architect's tool calls (a name plus JSON text) into tool executions with language-neutral results. */
class ToolDispatcher(private val registry: ToolRegistry) {
    fun definitions() = registry.definitions()

    suspend fun dispatch(name: String, argsJson: String, context: ToolContext): ToolResult {
        val tool = registry.find(name) ?: return ToolResult.Failed(LumaError.UNKNOWN_TOOL)
        val args = try {
            Json.parseToJsonElement(argsJson) as? JsonObject ?: return ToolResult.Failed(LumaError.BAD_TOOL_ARGS)
        } catch (_: SerializationException) {
            return ToolResult.Failed(LumaError.BAD_TOOL_ARGS)
        }
        return try {
            tool.call(args, context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LumaException) {
            ToolResult.Failed(e.error)
        } catch (_: SerializationException) {
            ToolResult.Failed(LumaError.BAD_TOOL_ARGS)
        } catch (_: Exception) {
            ToolResult.Failed(LumaError.ASSET_FAILED)
        }
    }
}
