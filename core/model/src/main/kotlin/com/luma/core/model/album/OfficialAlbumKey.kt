package com.luma.core.model.album

/** album_key values seeded by docs/database/schema.sql; also used as camera_profile.style_key. */
object OfficialAlbumKey {
    const val STICKERS = "stickers"
    const val GRIDS = "grids"
    const val LOOPS = "loops"
    const val TOON = "toon"
    const val ANIME = "anime"
    const val Y2K = "y2k"
    const val CYBER = "cyber"
    const val FILM = "film"
    const val PIXEL = "pixel"

    val all = listOf(STICKERS, GRIDS, LOOPS, TOON, ANIME, Y2K, CYBER, FILM, PIXEL)
}
