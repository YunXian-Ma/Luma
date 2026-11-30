package com.luma.feature.camera.create

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationText
import com.luma.core.creation.tools.ToolResult
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.PHOTO
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateReducerTest {
    private val design = CameraDesign("Anime Sakura", "A sakura portrait camera", CameraWorkflow(nodes = emptyList(), output = PHOTO))

    @Test
    fun sendAppendsUserAndStartsWorking() {
        val state = CreateReducer.onSend(CreateState(), "hi")

        assertEquals(listOf(ChatItem.User("hi")), state.items)
        assertEquals(Stage.WORKING, state.stage)
    }

    @Test
    fun toolEventsUpdateTheSameItemByCallId() {
        var state = CreateReducer.onSend(CreateState(), "a sakura camera")
        state = CreateReducer.onEvent(state, CreationEvent.ToolCalled("call-1", "generate_asset", "{}"))

        val running = state.items.filterIsInstance<ChatItem.Tool>().single()
        assertEquals("call-1", running.callId)
        assertEquals(ChatItem.ToolState.RUNNING, running.state)
        assertNull(running.assetId)

        val okJson = buildJsonObject { put("assetId", 42L) }
        state = CreateReducer.onEvent(state, CreationEvent.ToolFinished("call-1", "generate_asset", ToolResult.Ok(okJson)))

        val done = state.items.filterIsInstance<ChatItem.Tool>().single()
        assertEquals("call-1", done.callId)
        assertEquals(ChatItem.ToolState.DONE, done.state)
        assertEquals(42L, done.assetId)
        assertEquals(2, state.items.size)
    }

    @Test
    fun failedToolMarksItemFailed() {
        var state = CreateReducer.onSend(CreateState(), "a sakura camera")
        state = CreateReducer.onEvent(state, CreationEvent.ToolCalled("call-1", "generate_asset", "{}"))
        state = CreateReducer.onEvent(state, CreationEvent.ToolFinished("call-1", "generate_asset", ToolResult.Failed(LumaError.ASSET_FAILED)))

        val tool = state.items.filterIsInstance<ChatItem.Tool>().single()
        assertEquals(ChatItem.ToolState.FAILED, tool.state)
        assertNull(tool.assetId)
    }

    @Test
    fun questionSwitchesStageToQuestion() {
        var state = CreateReducer.onSend(CreateState(), "hi")
        val choices = listOf(CreationText.Key("creation.style.anime-sakura"), CreationText.Key("creation.style.cyber-neon"))
        state = CreateReducer.onEvent(state, CreationEvent.Question(CreationText.Key("creation.question.style"), choices))

        assertEquals(Stage.QUESTION, state.stage)
        val question = state.items.filterIsInstance<ChatItem.Question>().single()
        assertEquals(CreationText.Key("creation.question.style"), question.text)
        assertEquals(choices, question.choices)
    }

    @Test
    fun finalKeepsDesignAndEntersPreview() {
        var state = CreateReducer.onSend(CreateState(), "a sakura camera")
        state = CreateReducer.onEvent(state, CreationEvent.Final(design))

        assertEquals(Stage.PREVIEW, state.stage)
        assertEquals(design, state.design)
    }

    @Test
    fun failedEventShowsErrorAndReturnsToIdle() {
        var state = CreateReducer.onSend(CreateState(), "a sakura camera")
        state = CreateReducer.onEvent(state, CreationEvent.Failed(LumaError.ASSET_FAILED))

        assertEquals(Stage.IDLE, state.stage)
        val error = state.items.filterIsInstance<ChatItem.Error>().single()
        assertEquals(LumaError.ASSET_FAILED, error.error)
    }

    @Test
    fun onSavedSwitchesStageToSaved() {
        val saved = CreateReducer.onSaved(CreateState(stage = Stage.PREVIEW, design = design))

        assertTrue(saved.stage == Stage.SAVED)
    }
}
