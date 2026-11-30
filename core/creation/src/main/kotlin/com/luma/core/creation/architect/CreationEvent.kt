package com.luma.core.creation.architect

import com.luma.core.common.LumaError
import com.luma.core.creation.tools.ToolResult

/** One step a [CameraArchitect] reports while designing a camera; the UI renders these as they stream in. */
sealed interface CreationEvent {
    data class Thinking(val text: CreationText) : CreationEvent
    data class ToolCalled(val callId: String, val tool: String, val argsJson: String) : CreationEvent
    data class ToolFinished(val callId: String, val tool: String, val result: ToolResult) : CreationEvent
    data class Question(val text: CreationText, val choices: List<CreationText>) : CreationEvent
    data class Final(val design: CameraDesign) : CreationEvent
    data class Failed(val error: LumaError) : CreationEvent
}
