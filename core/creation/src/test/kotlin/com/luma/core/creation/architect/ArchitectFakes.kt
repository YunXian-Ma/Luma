package com.luma.core.creation.architect

import com.luma.core.common.LumaError
import com.luma.core.creation.tools.Tool
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import com.luma.core.creation.tools.ToolRegistry
import com.luma.core.creation.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A fake `generate_asset` tool for architect tests: on success returns sequential ids starting at
 * 101; if [failOnCall] (1-based) is reached, returns [ToolResult.Failed] instead.
 */
internal class FakeGenerateAssetTool(private val failOnCall: Int? = null) : Tool {
    override val name = "generate_asset"
    override val description = "fake generate_asset for architect tests"
    override val parametersSchema: JsonObject = buildJsonObject {}

    var callCount = 0
        private set

    override suspend fun call(args: JsonObject, context: ToolContext): ToolResult {
        callCount += 1
        if (callCount == failOnCall) return ToolResult.Failed(LumaError.ASSET_FAILED)
        return ToolResult.Ok(buildJsonObject { put("assetId", 100L + callCount) })
    }
}

internal fun dispatcherWith(tool: Tool): ToolDispatcher = ToolDispatcher(ToolRegistry(listOf(tool)))
