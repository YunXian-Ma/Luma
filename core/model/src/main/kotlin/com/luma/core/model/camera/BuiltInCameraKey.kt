package com.luma.core.model.camera

/**
 * profile_key values of the four capture modes implemented in code. Resource-pack cameras (AI and
 * sticker) are data only: a camera_profile row plus a pack, identified by their workflow mode.
 */
object BuiltInCameraKey {
    const val NATIVE = "native"
    const val CUTOUT = "cutout"
    const val NINE_GRID = "nine-grid"
    const val GIF = "gif"
}
