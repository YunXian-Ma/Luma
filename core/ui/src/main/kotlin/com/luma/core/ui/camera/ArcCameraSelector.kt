package com.luma.core.ui.camera

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaDims
import com.luma.core.designsystem.LumaShapes
import com.luma.core.model.camera.CameraProfile
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.luma.core.ui.R
import com.luma.core.ui.localizedName
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.withTimeoutOrNull

private const val STEP_DEG = 15f
private const val RADIUS_DP = 300f
private const val DROP = 0.95f
private const val DRAG_DP_PER_ITEM = 80f
private const val LONG_PRESS_MS = 450L
private const val DOUBLE_TAP_MS = 250L
private const val MIN_OFFSET = -0.35f
private const val MAX_OFFSET_MARGIN = 0.65f

/** Distance from the top of the selector area to the arc's centre line (half the active disc). */
val ArcCenterY: Dp = LumaDims.ArcActiveOuter / 2

private enum class Outcome { Up, Drag, Cancel }

/**
 * Prototype camera dial (`#arc`): items sit on a 300dp circle at 15 degree steps and the centred
 * item grows into the shutter. Drag moves a fractional offset that eases to the nearest item on
 * release; tap a side item to centre it. On the shutter: tap to shoot, double-tap to flip the
 * lens, hold to record.
 * The area's top edge must sit [ArcCenterY] above the arc centre line.
 */
@Composable
fun ArcCameraSelector(
    cameras: List<CameraProfile>,
    selectedIndex: Int,
    recording: Boolean,
    onSelect: (Int) -> Unit,
    onFocusChange: (index: Int, dragging: Boolean) -> Unit,
    onShutterTap: () -> Unit,
    onShutterDoubleTap: () -> Unit,
    onShutterLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    showAddSlot: Boolean = false,
    iconRotation: Float = 0f,
) {
    var pos by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentRecording by rememberUpdatedState(recording)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnFocus by rememberUpdatedState(onFocusChange)
    val currentTap by rememberUpdatedState(onShutterTap)
    val currentDoubleTap by rememberUpdatedState(onShutterDoubleTap)
    val currentLong by rememberUpdatedState(onShutterLongPress)
    val slotCount = cameras.size + if (showAddSlot) 1 else 0
    val touchSlop = LocalViewConfiguration.current.touchSlop

    LaunchedEffect(selectedIndex, dragging) {
        if (!dragging) {
            animate(pos, selectedIndex.toFloat(), animationSpec = tween(450, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))) { v, _ -> pos = v }
        }
    }

    BoxWithConstraints(
        modifier.pointerInput(slotCount) {
            val radius = RADIUS_DP.dp.toPx()
            val dragPx = DRAG_DP_PER_ITEM.dp.toPx()
            val centerY = ArcCenterY.toPx()
            val maxOffset = slotCount - MAX_OFFSET_MARGIN

            fun hitIndex(p: Offset): Int? {
                var best: Int? = null
                var bestDist = Float.MAX_VALUE
                for (i in 0 until slotCount) {
                    val d = i - pos
                    if (abs(d) > 4f) continue
                    val a = Math.toRadians((d * STEP_DEG).toDouble())
                    val cx = size.width / 2f + (sin(a) * radius).toFloat()
                    val cy = centerY + ((1 - cos(a)) * radius * DROP).toFloat()
                    val scale = 1f - min(abs(d), 3f) * 0.13f
                    val r = (if (abs(d) < 0.5f) LumaDims.ArcActiveOuter else LumaDims.ArcItem).toPx() / 2f * scale
                    val dist = hypot(p.x - cx, p.y - cy)
                    if (dist <= r && dist < bestDist) {
                        best = i
                        bestDist = dist
                    }
                }
                return best
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val hit = hitIndex(down.position)
                val onShutter = hit != null && hit == currentSelected
                val startPos = pos
                val canLongPress = onShutter && !currentRecording

                val outcome = withTimeoutOrNull(if (canLongPress) LONG_PRESS_MS else Long.MAX_VALUE) {
                    var result: Outcome? = null
                    while (result == null) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        result = when {
                            change == null -> Outcome.Cancel
                            !change.pressed -> Outcome.Up
                            abs(change.position.x - down.position.x) > touchSlop -> Outcome.Drag
                            else -> null
                        }
                    }
                    result
                }

                when (outcome) {
                    // Timed out while still pressed on the shutter: long press starts recording.
                    null -> {
                        currentLong()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                    }
                    Outcome.Up -> when {
                        !onShutter -> hit?.let { currentOnSelect(it) }
                        // Stopping a recording must not wait for the double-tap window.
                        currentRecording -> currentTap()
                        else -> {
                            val second = withTimeoutOrNull(DOUBLE_TAP_MS) { awaitFirstDown(requireUnconsumed = false) }
                            if (second != null && hitIndex(second.position) == currentSelected) {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == second.id }
                                    if (change == null || !change.pressed) break
                                }
                                currentDoubleTap()
                            } else {
                                currentTap()
                            }
                        }
                    }
                    Outcome.Drag -> {
                        dragging = true
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                            val dx = change.position.x - down.position.x
                            pos = (startPos - dx / dragPx).coerceIn(MIN_OFFSET, maxOffset)
                            currentOnFocus(pos.roundToInt().coerceIn(0, slotCount - 1), true)
                        }
                        val target = pos.roundToInt().coerceIn(0, (slotCount - 1).coerceAtLeast(0))
                        dragging = false
                        currentOnSelect(target)
                        currentOnFocus(target, false)
                    }
                    Outcome.Cancel -> Unit
                }
            }
        },
    ) {
        val radiusPx = with(LocalDensity.current) { RADIUS_DP.dp.toPx() }
        val originX = maxWidth / 2 - LumaDims.ArcActiveOuter / 2
        for (i in 0 until slotCount) {
            val d = i - pos
            if (abs(d) > 4.5f) continue
            val cam = cameras.getOrNull(i)
            key(cam?.id ?: Long.MIN_VALUE) {
                ArcItem(
                    camera = cam,
                    d = d,
                    radiusPx = radiusPx,
                    recording = recording,
                    iconRotation = iconRotation,
                    modifier = Modifier.offset(originX, ArcCenterY - LumaDims.ArcActiveOuter / 2),
                )
            }
        }
    }
}

@Composable
private fun ArcItem(camera: CameraProfile?, d: Float, radiusPx: Float, recording: Boolean, iconRotation: Float, modifier: Modifier) {
    val ad = min(abs(d), 3f)
    val active = abs(d) < 0.5f
    val t by animateFloatAsState(if (active) 1f else 0f, tween(300), label = "arcActive")
    val a = Math.toRadians((d * STEP_DEG).toDouble())
    val outer = lerp(LumaDims.ArcItem, LumaDims.ArcActiveOuter, t)
    val label = camera?.localizedName() ?: stringResource(R.string.camera_add_name)

    Box(
        modifier
            .size(LumaDims.ArcActiveOuter)
            .zIndex(10f - (ad * 3).roundToInt())
            .graphicsLayer {
                translationX = (sin(a) * radiusPx).toFloat()
                translationY = ((1 - cos(a)) * radiusPx * DROP).toFloat()
                rotationZ = d * STEP_DEG
                val s = 1f - ad * 0.13f
                scaleX = s
                scaleY = s
                this.alpha = 1f - ad * 0.28f
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(outer)
                .shadow(8.dp, LumaShapes.Circle, clip = false, ambientColor = Color.Black.copy(alpha = 0.42f), spotColor = Color.Black.copy(alpha = 0.42f))
                .clip(LumaShapes.Circle)
                .background(lerp(LumaColors.CamItemBg, LumaColors.ActiveRingGlass, t))
                .border(1.dp, lerp(LumaColors.CamBorder, Color.White.copy(alpha = 0.54f), t), LumaShapes.Circle),
        ) {
            if (camera != null) CameraCover(camera, Modifier.size(outer).alpha(1f - t), iconRotation) else AddCover(Modifier.size(outer))
        }
        if (camera != null && t > 0.01f) ShutterFace(camera, recording = recording, iconRotation = iconRotation, modifier = Modifier.size(LumaDims.ArcActiveOuter).alpha(t))
    }
}

/** White core, bezel ring and recording dot drawn over the active (centre) dial item. */
@Composable
private fun ShutterFace(camera: CameraProfile, recording: Boolean, iconRotation: Float, modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "recPulse")
        .animateFloat(1f, 0.35f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "recPulseAlpha")
    Box(modifier) {
        Canvas(Modifier.size(LumaDims.ArcActiveOuter)) {
            val c = center
            val coreD = LumaDims.ArcActiveCore.toPx()
            val coreR = coreD / 2
            val ringOuterR = LumaDims.ArcActiveRing.toPx() / 2
            val ringW = 5.dp.toPx()
            drawCircle(Color.Black.copy(alpha = 0.14f), coreR + 1.dp.toPx(), c + Offset(0f, 1.dp.toPx()))
            // CSS: radial-gradient(circle at 34% 28%, #fff 0, #fff 66%, #e7e9ec 100%)
            val coreBrush = Brush.radialGradient(
                colorStops = arrayOf(0f to Color.White, 0.66f to Color.White, 1f to LumaColors.ShutterBottom),
                center = c + Offset(-0.16f * coreD, -0.22f * coreD),
                radius = 0.976f * coreD,
            )
            drawCircle(coreBrush, coreR, c)
            drawCircle(Color.Black.copy(alpha = 0.58f), ringOuterR + 1.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            val ringColor = if (recording) LumaColors.RecordRed.copy(alpha = pulse) else Color(0xEBEFF2F6)
            drawCircle(ringColor, ringOuterR - ringW / 2, c, style = Stroke(ringW))
        }
        if (!recording) {
            Image(
                painterResource(camera.iconRes()),
                contentDescription = null,
                colorFilter = ColorFilter.tint(camera.coverColors().deep),
                modifier = Modifier.align(Alignment.Center).size(30.dp).graphicsLayer { rotationZ = iconRotation },
            )
        }
        if (recording) {
            Box(
                Modifier
                    .offset(76.dp, 14.dp)
                    .size(7.dp)
                    .shadow(7.dp, LumaShapes.Circle, clip = false, ambientColor = LumaColors.RecordGlowRed, spotColor = LumaColors.RecordGlowRed)
                    .background(LumaColors.RecordGlowRed, LumaShapes.Circle),
            )
        }
    }
}
