package com.luma.feature.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaDims
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.CameraKind
import com.luma.core.model.CameraProfile
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val STEP_DEG = 15f
private const val RADIUS_DP = 300f

/**
 * Arc-shaped camera dial: items sit on a circle (R=300dp, 15 degree step). Dragging moves a
 * fractional position that springs to the nearest item on release; tapping a side item centres it.
 */
@Composable
fun ArcCameraSelector(
    cameras: List<CameraProfile>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val position = remember { Animatable(selectedIndex.toFloat()) }
    val radiusPx = with(density) { RADIUS_DP.dp.toPx() }
    val stepPx = (radiusPx * Math.toRadians(STEP_DEG.toDouble())).toFloat()

    LaunchedEffect(selectedIndex) {
        if (abs(position.value - selectedIndex) > 0.001f) {
            position.animateTo(selectedIndex.toFloat(), spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(150.dp)
            .pointerInput(cameras.size) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val target = position.value.roundToInt().coerceIn(0, (cameras.size - 1).coerceAtLeast(0))
                        onSelect(target)
                        scope.launch { position.animateTo(target.toFloat(), spring(Spring.DampingRatioMediumBouncy)) }
                    },
                ) { change, drag ->
                    change.consume()
                    val next = (position.value - drag / stepPx).coerceIn(-0.4f, cameras.size - 0.6f)
                    scope.launch { position.snapTo(next) }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        cameras.forEachIndexed { i, cam ->
            val d = i - position.value
            val ad = minOf(abs(d), 3f)
            if (abs(d) > 4f) return@forEachIndexed
            val a = Math.toRadians((d * STEP_DEG).toDouble())
            val xPx = (sin(a) * radiusPx).toFloat()
            val yPx = ((1 - cos(a)) * radiusPx * 0.95).toFloat()
            val isCenter = i == selectedIndex && abs(d) < 0.5f
            val itemDp = if (isCenter) LumaDims.ArcActiveOuter else LumaDims.ArcItem
            Box(
                Modifier
                    .offset { IntOffset((xPx - itemDp.toPx() / 2).roundToInt(), (yPx + 20.dp.toPx()).roundToInt()) }
                    .size(itemDp)
                    .scale(1f - ad * 0.13f)
                    .alpha(1f - ad * 0.28f)
                    .clip(LumaShapes.Circle)
                    .background(if (isCenter) LumaColors.ActiveRingGlass else Color.Transparent)
                    .clickable(enabled = !isCenter) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(if (isCenter) LumaDims.ArcActiveCore else LumaDims.ArcItem)
                        .clip(LumaShapes.Circle)
                        .background(LumaColors.CamItemBg)
                        .border(1.5.dp, LumaColors.CamBorder, LumaShapes.Circle),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = cam.name.take(2), style = LumaType.Button, color = badgeColor(cam))
                }
            }
        }
    }
}

internal fun badgeColor(cam: CameraProfile): Color = when (cam.kind) {
    CameraKind.STANDARD -> LumaColors.IdWhite
    CameraKind.EFFECT -> LumaColors.IdBlue
    else -> LumaColors.IdRed
}
