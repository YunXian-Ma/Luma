package com.luma.feature.gallery.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.media.MediaAsset
import com.luma.core.ui.localizedName
import com.luma.feature.gallery.R
import java.io.File

private val TileShape = RoundedCornerShape(16.dp)
private val Step = 10.dp
private val TileHeight = 128.dp

/** One album as a pile of up to three covers leaning toward the top-right, with its name and set count below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCard(
    summary: AlbumSummary,
    resolve: (String) -> File,
    swayPhase: Int,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = LocalLumaPalette.current
    val sway by rememberInfiniteTransition(label = "albumSway").animateFloat(
        -0.6f, 0.6f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(swayPhase % 4 * 600)),
        label = "albumSwayAngle",
    )
    // An empty album (or one whose sets have no cover yet) shows a single placeholder tile.
    val covers: List<MediaAsset?> = summary.covers.ifEmpty { listOf(null) }
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(TileHeight + Step * 2).graphicsLayer { rotationZ = sway }) {
            val tileWidth = maxWidth - Step * 2
            covers.indices.reversed().forEach { depth ->
                val asset = covers[depth]
                Box(
                    Modifier
                        .offset(x = Step * depth, y = Step * (2 - depth))
                        .size(tileWidth, TileHeight)
                        .shadow(5.dp, TileShape, spotColor = palette.spot)
                        .clip(TileShape)
                        .background(palette.card)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(13.dp)),
                ) {
                    if (asset != null) {
                        LocalMedia(resolve(asset.thumbnailPath ?: asset.storagePath), Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize().background(palette.background), contentAlignment = Alignment.Center) {
                            StickerImage(Sticker.AlbumAll, Modifier.size(56.dp).graphicsLayer { alpha = 0.55f })
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                summary.localizedName(),
                style = LumaType.Button,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${summary.count}", style = LumaType.Tiny, color = palette.mute)
        }
    }
}

/** Last grid cell: create a new album. */
@Composable
internal fun NewAlbumCard(onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(TileHeight + Step * 2), contentAlignment = Alignment.Center) {
            StickerImage(Sticker.AlbumNew, Modifier.size(88.dp))
        }
        Text(stringResource(R.string.album_card_new), style = LumaType.Button, color = palette.mute, modifier = Modifier.padding(top = 4.dp))
    }
}
