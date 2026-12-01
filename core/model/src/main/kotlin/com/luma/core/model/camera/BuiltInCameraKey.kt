package com.luma.core.model.camera

/** profile_key values of the built-in cameras seeded by docs/database/schema.sql. */
object BuiltInCameraKey {
    const val NATIVE = "native"
    const val CUTOUT = "cutout"
    const val NINE_GRID = "nine-grid"
    const val GIF = "gif"
    const val AI_SUMMER_CARTOON = "ai-summer-cartoon"
    const val AI_SAKURA_CITY = "ai-sakura-city"
    const val AI_TROPICAL_ISLAND = "ai-tropical-island"
    const val STICKER_SUMMER_SKY = "sticker-summer-sky"
    const val STICKER_SAKURA_CITY = "sticker-sakura-city"
    const val STICKER_TROPICAL_ISLAND = "sticker-tropical-island"

    val all = setOf(
        NATIVE,
        CUTOUT,
        NINE_GRID,
        GIF,
        AI_SUMMER_CARTOON,
        AI_SAKURA_CITY,
        AI_TROPICAL_ISLAND,
        STICKER_SUMMER_SKY,
        STICKER_SAKURA_CITY,
        STICKER_TROPICAL_ISLAND,
    )
}
