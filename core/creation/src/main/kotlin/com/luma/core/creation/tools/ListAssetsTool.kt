package com.luma.core.creation.tools

import com.luma.core.creation.prompt.Prompts
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

class ListAssetsTool(private val prompts: Prompts, private val store: AssetStore) : Tool {
    override val name = "list_assets"
    override val description: String get() = prompts.toolDescription(name)
    override val parametersSchema: JsonObject = buildJsonObject {}

    override suspend fun call(args: JsonObject, context: ToolContext): ToolResult =
        ToolResult.Ok(buildJsonObject { put("assets", JsonArray(store.list(context.draftKey).map { it.toJson() })) })
}
