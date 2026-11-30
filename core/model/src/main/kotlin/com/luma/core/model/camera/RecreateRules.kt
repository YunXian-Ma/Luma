package com.luma.core.model.camera

import com.luma.core.model.media.MediaKind

/** Which cameras the set page's dial offers for the current item. */
object RecreateRules {
    fun canRecreate(camera: CameraProfile, source: MediaKind): Boolean = when {
        source == MediaKind.GIF -> false
        camera.kind == CameraKind.GIF -> source == MediaKind.VIDEO
        camera.kind == CameraKind.SPLIT -> true
        camera.isUserCreated && camera.kind == CameraKind.AI -> source == MediaKind.IMAGE
        camera.key == BuiltInCameraKey.CUTOUT -> true
        camera.kind == CameraKind.EFFECT -> source == MediaKind.IMAGE
        else -> false
    }
}
