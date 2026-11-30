package com.luma.core.creation.remote

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraArchitect
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import com.luma.core.creation.tools.ToolContext
import com.luma.core.creation.tools.ToolDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Chooses the local demo or configured remote architect only from the user's saved consent. */
class ConsentAwareCameraArchitect(
    private val local: CameraArchitect,
    private val remote: CameraArchitect?,
    private val remoteConsentEnabled: () -> Boolean,
) : CameraArchitect {
    override fun design(request: CreationRequest, dispatcher: ToolDispatcher, context: ToolContext): Flow<CreationEvent> =
        when {
            !remoteConsentEnabled() -> local.design(request, dispatcher, context)
            remote != null -> remote.design(request, dispatcher, context)
            else -> flowOf(CreationEvent.Failed(LumaError.AI_SERVICE_FAILED))
        }
}
