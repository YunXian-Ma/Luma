package com.luma.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.Sticker
import com.luma.core.model.album.Album
import com.luma.core.model.album.OfficialAlbumKey
import com.luma.core.model.camera.BuiltInCameraKey

@Composable
fun Album.localizedName(): String = name ?: stringResource(
    when (key) {
        OfficialAlbumKey.STICKERS -> R.string.album_stickers
        OfficialAlbumKey.GRIDS -> R.string.album_grids
        OfficialAlbumKey.LOOPS -> R.string.album_loops
        OfficialAlbumKey.TOON -> R.string.album_toon
        OfficialAlbumKey.ANIME -> R.string.album_anime
        OfficialAlbumKey.Y2K -> R.string.album_y2k
        OfficialAlbumKey.CYBER -> R.string.album_cyber
        OfficialAlbumKey.FILM -> R.string.album_film
        OfficialAlbumKey.PIXEL -> R.string.album_pixel
        else -> R.string.album_all
    },
)

/** Sticker for official albums; user albums draw their initial instead (null). */
fun Album.sticker(): Sticker? = when (key) {
    OfficialAlbumKey.STICKERS -> Sticker.AlbumStickers
    OfficialAlbumKey.GRIDS -> Sticker.AlbumGrids
    OfficialAlbumKey.LOOPS -> Sticker.AlbumLoops
    OfficialAlbumKey.TOON -> Sticker.AlbumToon
    OfficialAlbumKey.ANIME -> Sticker.AlbumAnime
    OfficialAlbumKey.Y2K -> Sticker.AlbumY2k
    OfficialAlbumKey.CYBER -> Sticker.AlbumCyber
    OfficialAlbumKey.FILM -> Sticker.AlbumFilm
    OfficialAlbumKey.PIXEL -> Sticker.AlbumPixel
    else -> null
}

/** Small badge showing which camera made an item; null for the native camera / unknown. */
fun cameraSticker(cameraKey: String?): Sticker? = when (cameraKey) {
    BuiltInCameraKey.CUTOUT -> Sticker.AlbumStickers
    BuiltInCameraKey.NINE_GRID -> Sticker.AlbumGrids
    BuiltInCameraKey.GIF -> Sticker.AlbumLoops
    else -> null
}
