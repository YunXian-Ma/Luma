package com.luma.feature.camera.create

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationText
import com.luma.core.creation.tools.ToolResult
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** One entry in the creation chat, in the order the architect (or the user) produced it. */
sealed interface ChatItem {
    data class User(val text: String) : ChatItem
    data class Status(val text: CreationText) : ChatItem
    data class Tool(val callId: String, val tool: String, val assetId: Long?, val state: ToolState) : ChatItem
    data class Question(val text: CreationText, val choices: List<CreationText>) : ChatItem
    data class Error(val error: LumaError) : ChatItem

    enum class ToolState { RUNNING, DONE, FAILED }
}

/** Where the conversation is: waiting for input, mid-design, asking the user something, or done. */
enum class Stage { IDLE, WORKING, QUESTION, PREVIEW, SAVED }

/** The whole creation chat: every item shown so far, the current [Stage], and the settled design once there is one. */
data class CreateState(val items: List<ChatItem> = emptyList(), val stage: Stage = Stage.IDLE, val design: CameraDesign? = null)

/** Pure folding of user input and [CreationEvent]s into [CreateState]; the view model owns all the I/O. */
object CreateReducer {
    fun onSend(state: CreateState, text: String): CreateState =
        state.copy(items = state.items + ChatItem.User(text), stage = Stage.WORKING)

    fun onEvent(state: CreateState, event: CreationEvent): CreateState = when (event) {
        is CreationEvent.Thinking -> state.copy(items = state.items + ChatItem.Status(event.text))
        is CreationEvent.ToolCalled ->
            state.copy(items = state.items + ChatItem.Tool(event.callId, event.tool, assetId = null, state = ChatItem.ToolState.RUNNING))
        is CreationEvent.ToolFinished -> state.copy(items = state.items.map { item -> item.withToolResult(event) })
        is CreationEvent.Question ->
            state.copy(items = state.items + ChatItem.Question(event.text, event.choices), stage = Stage.QUESTION)
        is CreationEvent.Final -> state.copy(design = event.design, stage = Stage.PREVIEW)
        is CreationEvent.Failed -> state.copy(items = state.items + ChatItem.Error(event.error), stage = Stage.IDLE)
    }

    fun onSaved(state: CreateState): CreateState = state.copy(stage = Stage.SAVED)

    private fun ChatItem.withToolResult(event: CreationEvent.ToolFinished): ChatItem {
        if (this !is ChatItem.Tool || callId != event.callId) return this
        return when (val result = event.result) {
            is ToolResult.Ok -> copy(assetId = result.json["assetId"]?.jsonPrimitive?.long, state = ChatItem.ToolState.DONE)
            is ToolResult.Failed -> copy(state = ChatItem.ToolState.FAILED)
        }
    }
}
