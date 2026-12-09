package com.luma.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** “新内容”角标：带有柔和脉冲缩放动画的强调色圆点。 */
@Composable
fun NewBadge(modifier: Modifier = Modifier, badgeSize: Dp = 30.dp) {
    // 无限循环缩放动画，营造轻柔的呼吸脉冲提示
    val pulse by rememberInfiniteTransition(label = "newBadge")
        .animateFloat(0.85f, 1.15f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "newBadgePulse")
    Box(
        modifier.size(badgeSize / 3)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .border(1.5.dp, Color.White, LumaShapes.Circle)
            .background(LocalLumaPalette.current.accent, LumaShapes.Circle),
    )
}

/** “生成中”状态指示器：外圈底环配合持续旋转的细圆弧。 */
@Composable
fun BusyBadge(modifier: Modifier = Modifier, badgeSize: Dp = 24.dp) {
    val accent = LocalLumaPalette.current.accent
    // 持续 360 度线性旋转角度
    val angle by rememberInfiniteTransition(label = "busyBadge")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "busyAngle")
    Canvas(modifier.size(badgeSize)) {
        val stroke = 2.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.85f), radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
        drawArc(accent, angle, 270f, useCenter = false, style = Stroke(stroke))
    }
}
