package com.luma.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.Sticker
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.camera.BuiltInCameraKey

/** "All" and "Recent" are localized here; user albums show their own name. */
@Composable
fun AlbumSummary.localizedName(): String = when (ref) {
    AlbumRef.All -> stringResource(R.string.album_all)
    AlbumRef.Recent -> stringResource(R.string.album_recent)
    is AlbumRef.User -> name.orEmpty()
}

/** Small badge showing which camera made an item; null for the native camera / unknown. */
fun cameraSticker(cameraKey: String?): Sticker? = when (cameraKey) {
    BuiltInCameraKey.CUTOUT -> Sticker.AlbumStickers
    BuiltInCameraKey.NINE_GRID -> Sticker.AlbumGrids
    BuiltInCameraKey.GIF -> Sticker.AlbumLoops
    else -> null
}
