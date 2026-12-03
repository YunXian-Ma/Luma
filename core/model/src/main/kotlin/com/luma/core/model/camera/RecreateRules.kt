package com.luma.core.model.camera

import com.luma.core.model.media.MediaKind

/** Which cameras the set page's dial offers for the current item. */
object RecreateRules {
    fun canRecreate(camera: CameraProfile, source: MediaKind): Boolean {
        if (camera.isUserCreated || source == MediaKind.GIF) return false
        return when {
            camera.kind == CameraKind.GIF -> source == MediaKind.VIDEO
            camera.kind == CameraKind.SPLIT -> true
            camera.key == BuiltInCameraKey.CUTOUT -> true
            // Resource-pack AI and sticker cameras both re-render a still photo.
            camera.kind == CameraKind.AI -> source == MediaKind.IMAGE
            else -> false
        }
    }
}
