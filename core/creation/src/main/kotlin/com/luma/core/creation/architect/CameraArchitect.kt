package com.luma.core.creation.architect

import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import kotlinx.coroutines.flow.Flow

/** Turns a [CreationRequest] into a stream of [CreationEvent]s, calling tools via [dispatcher] as needed. */
interface CameraArchitect {
    fun design(request: CreationRequest, dispatcher: ToolDispatcher, context: ToolContext): Flow<CreationEvent>
}
