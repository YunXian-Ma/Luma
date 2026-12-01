package com.luma.core.creation.remote

import com.luma.core.common.LumaError
import com.luma.core.creation.architect.CameraArchitect
import com.luma.core.creation.architect.CreationEvent
import com.luma.core.creation.architect.CreationRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Enforces endpoint configuration and saved consent before using the remote architect. */
class ConsentAwareCameraArchitect(
    private val remote: CameraArchitect?,
    private val remoteConsentEnabled: () -> Boolean,
) : CameraArchitect {
    override fun design(request: CreationRequest): Flow<CreationEvent> =
        when {
            remote == null -> flowOf(CreationEvent.Failed(LumaError.AI_NOT_CONFIGURED))
            !remoteConsentEnabled() -> flowOf(CreationEvent.Failed(LumaError.AI_CONSENT_REQUIRED))
            else -> remote.design(request)
        }
}
