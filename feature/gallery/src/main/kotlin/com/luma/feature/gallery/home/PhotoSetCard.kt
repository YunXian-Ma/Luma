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
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.BusyBadge
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.NewBadge
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.ui.cameraSticker
import com.luma.core.ui.timeAgoLabel
import java.io.File

private val TileShape = RoundedCornerShape(18.dp)
private val Step = 11.dp
private val TileHeight = 150.dp

/**
 * One photo set as a pile of up to three photos: newest in front (bottom-left), older ones
 * peeking toward the top-right. The whole pile sways a little.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoSetCard(
    summary: PhotoSetSummary,
    cameras: List<CameraProfile>,
    resolve: (String) -> File,
    swayPhase: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val sway by rememberInfiniteTransition(label = "sway").animateFloat(
        -1.2f, 1.2f,
        infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(swayPhase % 4 * 500)),
        label = "swayAngle",
    )
    // A set whose only work failed has no previews; show one blank tile so it can still be opened or deleted.
    val tiles: List<MediaAsset?> = summary.previews.ifEmpty { listOf(null) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(TileHeight + Step * 2 + 24.dp)
            .graphicsLayer { rotationZ = sway }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        val tileWidth = maxWidth - Step * 2
        tiles.indices.reversed().forEach { depth ->
            val asset = tiles[depth]
            Box(
                Modifier
                    .offset(x = Step * depth, y = Step * (2 - depth))
                    .size(tileWidth, TileHeight)
                    .shadow(8.dp, TileShape, spotColor = LumaColors.PopViolet.copy(alpha = 0.3f))
                    .clip(TileShape)
                    .background(Color.White)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                if (asset != null) {
                    LocalMedia(resolve(asset.thumbnailPath ?: asset.storagePath), Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(LumaColors.GalleryPaper))
                }
                if (depth == 0) {
                    val key = (summary.latest as? PhotoSetItem.Creation)?.work?.work?.cameraProfileId
                        ?.let { id -> cameras.firstOrNull { it.id == id }?.key }
                    cameraSticker(key)?.let { StickerImage(it, Modifier.align(Alignment.BottomStart).padding(4.dp).size(32.dp, 28.dp)) }
                }
            }
        }
        when {
            summary.processing -> BusyBadge(Modifier.align(Alignment.TopEnd).offset(4.dp, 4.dp), badgeSize = 28.dp)
            summary.unseen -> NewBadge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-2).dp), badgeSize = 40.dp)
        }
        if (summary.itemCount > 1) {
            Text(
                "${summary.itemCount}",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 30.dp)
                    .border(2.dp, Color.White, LumaShapes.Pill)
                    .background(Brush.horizontalGradient(listOf(LumaColors.PopMagenta, LumaColors.PopOrange)), LumaShapes.Pill)
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Text(
            timeAgoLabel(summary.set.lastActivityAt),
            color = Color(0xFF7A6CA6),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp),
        )
    }
}
