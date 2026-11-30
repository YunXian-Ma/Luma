package com.luma.core.creation.tools

import com.luma.core.common.LumaError
import kotlinx.coroutines.runBlocking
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
class ToolDispatcherTest {
    private val context = ToolContext("draft-1")

    private fun dispatch(name: String, args: String, dispatcher: ToolDispatcher = dispatcherWith()) =
        runBlocking { dispatcher.dispatch(name, args, context) }

    @Test
    fun unknownToolFails() {
        assertEquals(ToolResult.Failed(LumaError.UNKNOWN_TOOL), dispatch("make_coffee", "{}"))
    }

    @Test
    fun malformedJsonFails() {
        assertEquals(ToolResult.Failed(LumaError.BAD_TOOL_ARGS), dispatch("generate_asset", "{not json"))
        assertEquals(ToolResult.Failed(LumaError.BAD_TOOL_ARGS), dispatch("generate_asset", "[1,2]"))
    }

    @Test
    fun missingRequiredFieldFails() {
        assertEquals(ToolResult.Failed(LumaError.BAD_TOOL_ARGS), dispatch("generate_asset", """{"kind":"background","style":"anime"}"""))
    }

    @Test
    fun unknownKindAndExtraFieldsFail() {
        assertEquals(ToolResult.Failed(LumaError.BAD_TOOL_ARGS), dispatch("generate_asset", """{"kind":"sticker","style":"a","description":"b"}"""))
        assertEquals(ToolResult.Failed(LumaError.BAD_TOOL_ARGS), dispatch("generate_asset", """{"kind":"background","style":"a","description":"b","color":"red"}"""))
    }

    @Test
    fun oversizeAssetFails() {
        assertEquals(
            ToolResult.Failed(LumaError.BAD_TOOL_ARGS),
            dispatch("generate_asset", """{"kind":"background","style":"a","description":"b","width":4096,"height":1024}"""),
        )
    }

    @Test
    fun serviceFailureBecomesAssetFailed() {
        val dispatcher = dispatcherWith(service = FakeAssetService(failure = IllegalStateException("boom")))
        assertEquals(
            ToolResult.Failed(LumaError.ASSET_FAILED),
            dispatch("generate_asset", """{"kind":"background","style":"a","description":"b"}""", dispatcher),
        )
    }

    @Test
    fun listAssetsReturnsOnlyTheDraftsAssets() {
        val store = FakeAssetStore()
        val dispatcher = dispatcherWith(store = store)
        dispatch("generate_asset", """{"kind":"decoration","style":"sakura","description":"petals"}""", dispatcher)
        runBlocking { store.save(android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888), AssetSpec(com.luma.core.model.camera.AssetKind.BACKGROUND, "x", "other draft"), "fake", "draft-2") }
        val result = dispatch("list_assets", "{}", dispatcher) as ToolResult.Ok
        val assets = result.json.getValue("assets") as kotlinx.serialization.json.JsonArray
        assertEquals(1, assets.size)
        assertTrue(assets[0].toString().contains("decoration"))
    }
}
