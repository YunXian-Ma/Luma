package com.luma.core.creation.tools

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GenerateAssetToolTest {
    @Test
    fun generateAssetReturnsIdKindAndSize() {
        val service = FakeAssetService()
        val store = FakeAssetStore()
        val result = runBlocking {
            dispatcherWith(service, store).dispatch(
                "generate_asset",
                """{"kind":"glow_texture","style":"neon","description":"blue rim light","width":512,"height":1024}""",
                ToolContext("draft-9"),
            )
        } as ToolResult.Ok
        val json = result.json
        assertEquals(1L, json.getValue("assetId").jsonPrimitive.content.toLong())
        assertEquals("glow_texture", json.getValue("kind").jsonPrimitive.content)
        assertEquals(512, json.getValue("width").jsonPrimitive.content.toInt())
        assertEquals(1024, json.getValue("height").jsonPrimitive.content.toInt())
        assertEquals("ready", json.getValue("status").jsonPrimitive.content)
        assertEquals("draft-9", store.saved.single().first)
        // The rendered prompt comes from prompts/asset_generation and carries the reduced aspect ratio.
        assertTrue(service.lastPrompt!!.contains("1:2"))
        assertTrue(service.lastPrompt!!.contains("blue rim light"))
    }

    @Test
    fun toolSchemaMarksKindStyleDescriptionRequired() {
        val tool = GenerateAssetTool(testPrompts, FakeAssetService(), FakeAssetStore())
        val required = tool.parametersSchema.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet()
        assertEquals(setOf("kind", "style", "description"), required)
        assertTrue(tool.parametersSchema.getValue("properties").jsonObject.keys.containsAll(listOf("kind", "style", "description", "width", "height", "referenceAssetId")))
    }

    @Test
    fun listAssetsHasAnEmptyObjectSchemaAndDescription() {
        val tool = ListAssetsTool(testPrompts, FakeAssetStore())
        assertEquals(0, tool.parametersSchema.size)
        assertTrue(tool.description.isNotBlank())
        assertTrue(JsonArray(emptyList()).isEmpty())
    }
}
