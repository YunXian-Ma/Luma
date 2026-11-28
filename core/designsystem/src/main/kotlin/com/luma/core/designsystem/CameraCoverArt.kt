package com.luma.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/** Square full-bleed dial covers meant to be center-cropped into a circle; replace the webp files to restyle. */
enum class CameraCoverArt(@DrawableRes val res: Int) {
    Native(R.drawable.camera_cover_native),
    Cutout(R.drawable.camera_cover_cutout),
    NineGrid(R.drawable.camera_cover_nine_grid),
    Gif(R.drawable.camera_cover_gif),
    Add(R.drawable.camera_cover_add),
}

@Composable
fun CameraCoverImage(art: CameraCoverArt, modifier: Modifier = Modifier) {
    Image(painterResource(art.res), null, modifier, contentScale = ContentScale.Crop)
}
