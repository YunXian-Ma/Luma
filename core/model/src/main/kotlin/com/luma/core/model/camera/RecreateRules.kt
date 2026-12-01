package com.luma.core.model.camera

import com.luma.core.model.media.MediaKind

/** Which cameras the set page's dial offers for the current item. */
object RecreateRules {
    private val imageOnlyCameraKeys = setOf(
        BuiltInCameraKey.AI_SUMMER_CARTOON,
        BuiltInCameraKey.AI_SAKURA_CITY,
        BuiltInCameraKey.AI_TROPICAL_ISLAND,
        BuiltInCameraKey.STICKER_SUMMER_SKY,
        BuiltInCameraKey.STICKER_SAKURA_CITY,
        BuiltInCameraKey.STICKER_TROPICAL_ISLAND,
    )

    fun canRecreate(camera: CameraProfile, source: MediaKind): Boolean {
        if (camera.isUserCreated || camera.key !in BuiltInCameraKey.all || source == MediaKind.GIF) return false
        return when {
            camera.kind == CameraKind.GIF -> source == MediaKind.VIDEO
            camera.kind == CameraKind.SPLIT -> true
            camera.key == BuiltInCameraKey.CUTOUT -> true
            camera.key in imageOnlyCameraKeys -> source == MediaKind.IMAGE
            else -> false
        }
    }
}
