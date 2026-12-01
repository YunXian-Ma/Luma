package com.luma.feature.camera.create

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraDesign
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationText
import com.luma.core.workflow.CameraWorkflowMode

/** User input and visible progress/errors from a single creation request. */
sealed interface ChatItem {
    data class User(val text: String) : ChatItem
    data class Status(val text: CreationText) : ChatItem
    data class Error(val error: LumaError) : ChatItem
}

/** Where the one-shot creation request is: idle, generating, or ready to save. */
enum class Stage { IDLE, WORKING, PREVIEW, READY_TO_SAVE, SAVED }

/** Visible progress for one prompt-generation request and the settled design once there is one. */
data class CreateState(val items: List<ChatItem> = emptyList(), val stage: Stage = Stage.IDLE, val design: CameraDesign? = null)

/** Pure folding of user input and [CreationEvent]s; the view model owns all the I/O. */
object CreateReducer {
    fun onSend(state: CreateState, text: String): CreateState =
        state.copy(items = state.items + ChatItem.User(text), stage = Stage.WORKING)

    fun onEvent(state: CreateState, event: CreationEvent): CreateState = when (event) {
        is CreationEvent.Thinking -> state.copy(items = state.items + ChatItem.Status(event.text))
        is CreationEvent.Final -> state.copy(
            design = event.design,
            stage = if (event.design.workflow.mode == CameraWorkflowMode.AI_CREATIVE) Stage.READY_TO_SAVE else Stage.PREVIEW,
        )
        is CreationEvent.Failed -> state.copy(items = state.items + ChatItem.Error(event.error), stage = Stage.IDLE)
    }

    fun onSaved(state: CreateState): CreateState = state.copy(stage = Stage.SAVED)
}
