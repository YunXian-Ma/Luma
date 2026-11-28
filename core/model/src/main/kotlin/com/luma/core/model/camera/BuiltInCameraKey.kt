package com.luma.core.model.camera

/** profile_key values of the built-in cameras seeded by docs/database/schema.sql. */
object BuiltInCameraKey {
    const val NATIVE = "native"
    const val CUTOUT = "cutout"
    const val NINE_GRID = "nine-grid"
    const val GIF = "gif"

    val all = setOf(NATIVE, CUTOUT, NINE_GRID, GIF)
}
