package com.luma.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/** Sticker-style artwork generated to match the launcher icon; replace the webp files to restyle. */
enum class Sticker(@DrawableRes val res: Int) {
    AlbumAll(R.drawable.sticker_album_all),
    AlbumStickers(R.drawable.sticker_album_stickers),
    AlbumGrids(R.drawable.sticker_album_grids),
    AlbumLoops(R.drawable.sticker_album_loops),
    AlbumToon(R.drawable.sticker_album_toon),
    AlbumAnime(R.drawable.sticker_album_anime),
    AlbumY2k(R.drawable.sticker_album_y2k),
    AlbumCyber(R.drawable.sticker_album_cyber),
    AlbumFilm(R.drawable.sticker_album_film),
    AlbumPixel(R.drawable.sticker_album_pixel),
    AlbumNew(R.drawable.sticker_album_new),
    BadgeNew(R.drawable.sticker_badge_new),
}

@Composable
fun StickerImage(sticker: Sticker, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Image(painterResource(sticker.res), contentDescription, modifier, contentScale = ContentScale.Fit)
}
