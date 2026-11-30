package com.luma.core.creation.tools

import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.creation.prompt.Prompts
import com.luma.core.model.camera.AssetKind
import kotlinx.schema.generator.json.serialization.SerializationClassJsonSchemaGenerator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private val ToolArgsJson = Json { ignoreUnknownKeys = false }

private const val MIN_SIDE = 64
private const val MAX_SIDE = 1024

class GenerateAssetTool(
    private val prompts: Prompts,
    private val service: AssetProcessingService,
    private val store: AssetStore,
) : Tool {
    override val name = "generate_asset"
    override val description: String get() = prompts.toolDescription(name)

    override val parametersSchema: JsonObject by lazy {
        val generator = SerializationClassJsonSchemaGenerator.Default
        Json.parseToJsonElement(generator.encodeToString(generator.generateSchema(AssetSpec.serializer().descriptor))) as JsonObject
    }

    override suspend fun call(args: JsonObject, context: ToolContext): ToolResult {
        val spec = ToolArgsJson.decodeFromJsonElement(AssetSpec.serializer(), args)
        ensure(spec.width in MIN_SIDE..MAX_SIDE && spec.height in MIN_SIDE..MAX_SIDE, LumaError.BAD_TOOL_ARGS)
        val bitmap = service.generate(spec, prompts.assetPrompt(spec.kind, spec.style, spec.description, aspectOf(spec)))
        val asset = store.save(bitmap, spec, service.adapterKey, context.draftKey)
        return ToolResult.Ok(asset.toJson(status = "ready"))
    }

    private fun aspectOf(spec: AssetSpec): String {
        val divisor = generateSequence(spec.width to spec.height) { (a, b) -> if (b == 0) null else b to a % b }.last().first
        return "${spec.width / divisor}:${spec.height / divisor}"
    }
}

internal fun GeneratedAsset.toJson(status: String? = null): JsonObject = buildJsonObject {
    put("assetId", id)
    put("kind", ToolArgsJson.encodeToJsonElement(AssetKind.serializer(), kind).jsonPrimitive.content)
    put("width", width)
    put("height", height)
    if (status != null) put("status", status)
}
