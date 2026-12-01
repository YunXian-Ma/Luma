package com.luma.core.creation.architect

import kotlinx.coroutines.flow.Flow

/** Turns one [CreationRequest] into a camera design without retaining a multi-turn conversation. */
interface CameraArchitect {
    fun design(request: CreationRequest): Flow<CreationEvent>
}
