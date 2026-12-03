package com.luma.feature.gallery.set

import android.widget.VideoView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.luma.core.designsystem.BusyBadge
import com.luma.core.designsystem.FramedPhoto
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.ui.storedErrorText
import com.luma.feature.gallery.R
import java.io.File
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import com.luma.core.ui.R as UiR

private val CardShape = RoundedCornerShape(24.dp)

/**
 * One item of the set, flung upward to delete. Photos hug their own aspect ratio with no frame (cutouts
 * float with no backing at all), pinch to zoom in place, and open full screen on a tap.
 */
@Composable
internal fun ItemPage(
    item: PhotoSetItem,
    file: (MediaAsset) -> File,
    videoFile: (MediaAsset) -> File,
    onDelete: () -> Unit,
    onOpenTiles: (List<File>, Int) -> Unit,
    onOpenPhoto: (File) -> Unit,
    onRetry: (Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestOnDelete by rememberUpdatedState(onDelete)
    val offsetY = remember { Animatable(0f) }
    LaunchedEffect(item.key) { offsetY.snapTo(0f) }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val travel = constraints.maxHeight.toFloat()
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .graphicsLayer {
                    translationY = offsetY.value
                    rotationZ = offsetY.value / travel * 8f
                    alpha = 1f - (-offsetY.value / travel).coerceIn(0f, 1f) * 0.7f
                }
                .pointerInput(item.key, travel) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offsetY.value < -travel * 0.22f) {
                                    offsetY.animateTo(-travel * 1.2f, tween(220))
                                    latestOnDelete()
                                } else {
                                    offsetY.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offsetY.animateTo(0f, spring()) } },
                    ) { change, dy ->
                        change.consume()
                        scope.launch { offsetY.snapTo((offsetY.value + dy).coerceAtMost(0f)) }
                    }
                }
                .clipToBounds(),
        ) {
            ItemContent(item, file, videoFile, onOpenTiles, onOpenPhoto, onRetry)
        }
    }
}

@Composable
private fun ItemContent(
    item: PhotoSetItem,
    file: (MediaAsset) -> File,
    videoFile: (MediaAsset) -> File,
    onOpenTiles: (List<File>, Int) -> Unit,
    onOpenPhoto: (File) -> Unit,
    onRetry: (Long) -> Unit,
) {
    val primary = PhotoSetItems.primaryAsset(item)
    val panel = Modifier.fillMaxSize().clip(CardShape).background(Color.White.copy(alpha = 0.06f))
    val work = (item as? PhotoSetItem.Creation)?.work
    when {
        work != null && (work.work.status == WorkStatus.PROCESSING || work.work.status == WorkStatus.DRAFT) -> Box(panel, contentAlignment = Alignment.Center) {
            primary?.let { LocalMedia(file(it), Modifier.fillMaxSize().alpha(0.45f), ContentScale.Fit) }
            BusyBadge(badgeSize = 56.dp)
        }
        work != null && work.work.status == WorkStatus.FAILED -> Box(panel, contentAlignment = Alignment.Center) {
            primary?.let { LocalMedia(file(it), Modifier.fillMaxSize().alpha(0.3f), ContentScale.Fit) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(storedErrorText(work.work.errorMessage), style = LumaType.Body, color = Color.White, textAlign = TextAlign.Center)
                Text(
                    stringResource(UiR.string.action_retry), style = LumaType.Button, color = Color.White,
                    modifier = Modifier.padding(top = 12.dp).background(LocalLumaPalette.current.accent, LumaShapes.Pill)
                        .clickable { onRetry(work.work.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        work != null && work.work.kind == WorkKind.IMAGE_SPLIT -> GridBoard(work.outputs.map(file), onOpenTiles)
        item is PhotoSetItem.Original && item.asset.kind == MediaKind.VIDEO -> Box(panel) { VideoContent(item.asset, file, videoFile) }
        primary != null && primary.kind == MediaKind.IMAGE -> {
            val photo = file(primary)
            val transparent = primary.mimeType == "image/png"
            FramedPhoto(photo, Modifier.fillMaxSize(), frameless = transparent, onTap = { onOpenPhoto(photo) })
        }
        else -> primary?.let { LocalMedia(file(it), Modifier.fillMaxSize(), ContentScale.Fit) }
    }
}

/** Grid result shown as the board you would post; tap a tile to look at it alone. */
@Composable
private fun GridBoard(tiles: List<File>, onOpenTiles: (List<File>, Int) -> Unit) {
    val cols = ceil(sqrt(tiles.size.toDouble())).toInt().coerceAtLeast(1)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().aspectRatio(1f).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            tiles.chunked(cols).forEachIndexed { r, row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEachIndexed { c, tile ->
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).clickable { onOpenTiles(tiles, r * cols + c) }) {
                            LocalMedia(tile, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoContent(asset: MediaAsset, file: (MediaAsset) -> File, videoFile: (MediaAsset) -> File) {
    var playing by remember(asset.id) { mutableStateOf(false) }
    if (playing) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoPath(videoFile(asset).absolutePath)
                    setOnCompletionListener { playing = false }
                    start()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        val playLabel = stringResource(R.string.set_play)
        Box(Modifier.fillMaxSize().clickable { playing = true }.semantics { contentDescription = playLabel }, contentAlignment = Alignment.Center) {
            LocalMedia(file(asset), Modifier.fillMaxSize(), ContentScale.Fit)
            Box(Modifier.size(64.dp).background(Color.Black.copy(alpha = 0.45f), LumaShapes.Circle), contentAlignment = Alignment.Center) {
                LumaIconGlyph(LumaIcon.Play, Color.White, size = 28.dp)
            }
        }
    }
}
