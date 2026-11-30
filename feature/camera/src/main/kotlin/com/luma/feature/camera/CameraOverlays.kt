package com.luma.feature.camera

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.common.formatDuration
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.workflow.AssetFit
import com.luma.core.workflow.BlendMode as WorkflowBlendMode
import com.luma.core.workflow.PreviewOverlay
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Camera name with a one-line hint; [rotation] keeps it upright when the phone is turned. */
@Composable
internal fun CameraLabel(name: String, description: String?, rotation: Float, modifier: Modifier = Modifier) {
    Column(
        modifier.graphicsLayer { rotationZ = rotation },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, style = LumaType.CamName.copy(shadow = LabelShadow), color = Color.White)
        description?.let {
            Text(
                it, style = LumaType.Body.copy(shadow = LabelShadow), color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 280.dp),
            )
        }
    }
}

/** Blinking red dot + elapsed time, shown while a video or GIF clip records. */
@Composable
internal fun RecordingBadge(elapsedMs: Long, rotation: Float, modifier: Modifier = Modifier) {
    val blink by rememberInfiniteTransition(label = "recDot")
        .animateFloat(1f, 0.35f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "recDotAlpha")
    Row(
        modifier
            .graphicsLayer { rotationZ = rotation }
            .clip(LumaShapes.Pill)
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(8.dp).alpha(blink).background(LumaColors.RecordRed, LumaShapes.Circle))
        Text(formatDuration(elapsedMs), style = LumaType.Caption.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"), color = Color.White)
    }
}

/**
 * Pinch-zoom indicator: a track from [minZoom] to [maxZoom] on a log scale (so 1x-2x gets as much
 * room as 2x-4x), a 1x tick, and the current value in a pill that stays upright.
 */
@Composable
internal fun ZoomBar(zoom: Float, minZoom: Float, maxZoom: Float, rotation: Float, modifier: Modifier = Modifier) {
    val span = (ln(maxZoom) - ln(minZoom)).coerceAtLeast(0.0001f)
    fun fraction(z: Float) = ((ln(z.coerceIn(minZoom, maxZoom)) - ln(minZoom)) / span).coerceIn(0f, 1f)
    val trackWidth = 220.dp

    BoxWithConstraints(modifier.width(trackWidth).height(56.dp)) {
        val thumbX = maxWidth * fraction(zoom)
        Text(
            String.format(Locale.US, "%.1f×", zoom),
            style = LumaType.Tiny.copy(fontFeatureSettings = "tnum"),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = thumbX - 22.dp)
                .width(44.dp)
                .graphicsLayer { rotationZ = rotation }
                .clip(LumaShapes.Pill)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(vertical = 4.dp),
            textAlign = TextAlign.Center,
        )
        Canvas(Modifier.align(Alignment.BottomStart).width(trackWidth).height(20.dp)) {
            val y = size.height / 2
            val stroke = 2.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
            val x = size.width * fraction(zoom)
            drawLine(Color.White, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
            if (minZoom < 1f) {
                val oneX = size.width * fraction(1f)
                drawLine(Color.White.copy(alpha = 0.8f), Offset(oneX, y - 5.dp.toPx()), Offset(oneX, y + 5.dp.toPx()), 1.5.dp.toPx())
            }
            drawCircle(Color.White, 7.dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
internal fun GridOverlay(modifier: Modifier, inset: Boolean) {
    Canvas(modifier) {
        val top = if (inset) size.height * 0.14f else 0f
        val bottom = if (inset) size.height * 0.84f else size.height
        val h = bottom - top
        val stroke = 1.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3f
            drawLine(LumaColors.GridLine, Offset(x, top), Offset(x, bottom), stroke)
            val y = top + h * i / 3f
            drawLine(LumaColors.GridLine, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

/**
 * Canvas-placed asset decorations from a workflow camera's [com.luma.core.workflow.PreviewPlan],
 * drawn over the same frame area as [GridOverlay]. Purely visual: no pointer input is attached, so
 * it never steals the preview's pinch-zoom gesture. An overlay whose asset file can't be resolved
 * (e.g. deleted from disk) is skipped rather than shown broken.
 */
@Composable
internal fun WorkflowOverlays(overlays: List<PreviewOverlay>, file: suspend (Long) -> File?, modifier: Modifier) {
    if (overlays.isEmpty()) return
    BoxWithConstraints(modifier) {
        for (overlay in overlays) {
            WorkflowOverlayItem(
                overlay = overlay,
                file = file,
                frameWidth = maxWidth,
                frameHeight = maxHeight,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}

@Composable
private fun WorkflowOverlayItem(
    overlay: PreviewOverlay,
    file: suspend (Long) -> File?,
    frameWidth: Dp,
    frameHeight: Dp,
    modifier: Modifier,
) {
    val assetFile by produceState<File?>(null, overlay.assetId) {
        value = withContext(Dispatchers.IO) { file(overlay.assetId) }
    }
    val width = frameWidth * overlay.scale
    val height = frameHeight * overlay.scale
    assetFile?.let {
        LocalMedia(
            file = it,
            contentScale = overlay.fit.toContentScale(),
            modifier = modifier
                .offset(x = frameWidth * overlay.anchorX - width / 2, y = frameHeight * overlay.anchorY - height / 2)
                .width(width)
                .height(height)
                .graphicsLayer {
                    rotationZ = overlay.rotationDeg
                    alpha = overlay.opacity
                    blendMode = overlay.mode.toComposeBlendMode()
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        )
    }
}

private fun AssetFit.toContentScale(): ContentScale = when (this) {
    AssetFit.COVER -> ContentScale.Crop
    AssetFit.CONTAIN -> ContentScale.Fit
    AssetFit.STRETCH -> ContentScale.FillBounds
}

private fun WorkflowBlendMode.toComposeBlendMode(): ComposeBlendMode = when (this) {
    WorkflowBlendMode.NORMAL -> ComposeBlendMode.SrcOver
    WorkflowBlendMode.SCREEN -> ComposeBlendMode.Screen
    WorkflowBlendMode.ADD -> ComposeBlendMode.Plus
    WorkflowBlendMode.MULTIPLY -> ComposeBlendMode.Multiply
}

@Composable
internal fun LevelOverlay(correction: Float, upright: Float, modifier: Modifier) {
    val tint = if (abs(correction) <= 1f) LocalLumaPalette.current.accent else Color.White
    Canvas(modifier.graphicsLayer { rotationZ = upright }.size(104.dp, 24.dp)) {
        val y = size.height / 2f
        val marker = size.width * 0.13f
        drawLine(Color.White, Offset(0f, y), Offset(marker, y), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Color.White, Offset(size.width - marker, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
    }
    Canvas(modifier.graphicsLayer { rotationZ = upright + correction }.size(64.dp, 24.dp)) {
        val y = size.height / 2f
        val start = Offset(0f, y)
        val end = Offset(size.width, y)
        drawLine(Color.Black.copy(alpha = 0.55f), start, end, 5.dp.toPx(), StrokeCap.Round)
        drawLine(tint, start, end, 2.dp.toPx(), StrokeCap.Round)
    }
}

/** Soft shadow so white labels stay readable over bright scenes. */
private val LabelShadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), blurRadius = 6f)
