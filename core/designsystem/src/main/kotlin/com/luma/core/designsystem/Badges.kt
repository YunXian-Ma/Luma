package com.luma.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** "Something new" marker: the winking mascot, wobbling. */
@Composable
fun NewBadge(modifier: Modifier = Modifier, badgeSize: Dp = 30.dp) {
    val tilt by rememberInfiniteTransition(label = "newBadge")
        .animateFloat(-6f, 8f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "newBadgeTilt")
    StickerImage(
        Sticker.BadgeNew,
        modifier.size(badgeSize).graphicsLayer {
            rotationZ = tilt
            val s = 1f + (tilt + 6f) / 14f * 0.15f
            scaleX = s
            scaleY = s
        },
    )
}

/** "Still generating" marker: a spinning rainbow disc with a white rim. */
@Composable
fun BusyBadge(modifier: Modifier = Modifier, badgeSize: Dp = 24.dp) {
    val angle by rememberInfiniteTransition(label = "busyBadge")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "busyAngle")
    Canvas(modifier.size(badgeSize)) {
        rotate(angle) { drawCircle(Brush.sweepGradient(LumaColors.PopGradient + LumaColors.PopViolet)) }
        drawCircle(Color.White, style = Stroke(2.5.dp.toPx()))
        drawCircle(Color.White, radius = size.minDimension / 7f)
    }
}
