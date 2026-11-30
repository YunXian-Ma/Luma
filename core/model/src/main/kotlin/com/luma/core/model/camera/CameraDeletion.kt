package com.luma.core.model.camera

import com.luma.core.common.LumaError

/** Whether [camera] may be deleted; null means it is allowed. */
object CameraDeletion {
    fun check(camera: CameraProfile, otherAppliedUnlockedCount: Int): LumaError? = when {
        !camera.isUserCreated -> LumaError.CAMERA_BUILT_IN
        camera.isEnabled && camera.isUnlocked && otherAppliedUnlockedCount == 0 -> LumaError.CAMERA_LAST_APPLIED
        else -> null
    }
}
