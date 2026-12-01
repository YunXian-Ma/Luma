package com.luma.core.creation.architect

import com.luma.core.common.LumaError

/** Result and progress from one camera design request. */
sealed interface CreationEvent {
    data class Thinking(val text: CreationText) : CreationEvent
    data class Final(val design: CameraDesign) : CreationEvent
    data class Failed(val error: LumaError) : CreationEvent
}
