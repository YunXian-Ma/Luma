package com.luma.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Luma 设计系统内置的矢量图标枚举。 */
enum class LumaIcon {
    Gallery, Photo, More, Flip, Flash, FlashOff, Plus, Minus, Close, Back, Share, Save, Grid, Add, Play, Retry, Check,
    Camera, Moments, Person, Settings, Edit, Language, Storage, Privacy, Info,
}

/**
 * 基于 Canvas 手绘的轻量级线性图标集，无需引入额外图标字体或矢量资源依赖。
 */
@Composable
fun LumaIconGlyph(icon: LumaIcon, tint: Color, modifier: Modifier = Modifier, size: Dp = LumaDims.Icon) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.1f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, Offset(w * x1, h * y1), Offset(w * x2, h * y2), strokeWidth = sw, cap = StrokeCap.Round)
        when (icon) {
            LumaIcon.Info -> {
                drawCircle(tint, w * 0.4f, style = stroke)
                drawCircle(tint, w * 0.05f, Offset(w * 0.5f, h * 0.33f))
                line(0.5f, 0.50f, 0.5f, 0.68f)
            }
            LumaIcon.Language -> {
                drawCircle(tint, w * 0.4f, style = stroke)
                drawOval(tint, Offset(w * 0.32f, h * 0.10f), Size(w * 0.36f, h * 0.80f), style = stroke)
                line(0.14f, 0.50f, 0.86f, 0.50f)
            }
            LumaIcon.Storage -> {
                drawRoundRect(tint, Offset(w * 0.1f, h * 0.23f), Size(w * 0.8f, h * 0.54f),
                    androidx.compose.ui.geometry.CornerRadius(w * 0.1f), style = stroke)
                line(0.12f, 0.52f, 0.88f, 0.52f)
                line(0.70f, 0.65f, 0.75f, 0.65f)
            }
            LumaIcon.Privacy -> {
                val shield = Path().apply {
                    moveTo(w * 0.50f, h * 0.08f)
                    lineTo(w * 0.84f, h * 0.22f)
                    lineTo(w * 0.84f, h * 0.49f)
                    quadraticTo(w * 0.84f, h * 0.72f, w * 0.50f, h * 0.91f)
                    quadraticTo(w * 0.16f, h * 0.72f, w * 0.16f, h * 0.49f)
                    lineTo(w * 0.16f, h * 0.22f)
                    close()
                }
                drawPath(shield, tint, style = stroke)
            }
            LumaIcon.Gallery -> {
                val r = w * 0.34f
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.12f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
                drawRoundRect(tint, Offset(w * 0.54f, h * 0.12f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.54f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
                drawRoundRect(tint, Offset(w * 0.54f, h * 0.54f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
            }
            LumaIcon.Photo -> {
                // 原型相机页相册入口图标：圆角相框、太阳与山丘折线（基于 24 单位网格）。
                val u = w / 24f
                drawRoundRect(tint, Offset(3 * u, 4 * u), Size(18 * u, 16 * u), androidx.compose.ui.geometry.CornerRadius(3 * u), Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(tint, 2 * u, Offset(9 * u, 10 * u), style = Stroke(width = 1.8f * u))
                drawPath(
                    Path().apply { moveTo(21 * u, 16 * u); relativeLineTo(-5 * u, -5 * u); relativeLineTo(-8 * u, 8 * u) },
                    tint, style = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            LumaIcon.More -> listOf(0.2f, 0.5f, 0.8f).forEach { drawCircle(tint, w * 0.075f, Offset(w * it, h * 0.5f)) }
            LumaIcon.Flip -> {
                val u = w / 24f
                val p = Path().apply {
                    moveTo(7 * u, 7 * u); relativeLineTo(10 * u, 0f); relativeLineTo(-2.5f * u, -2.5f * u)
                    moveTo(17 * u, 17 * u); relativeLineTo(-10 * u, 0f); relativeLineTo(2.5f * u, 2.5f * u)
                    moveTo(19 * u, 7 * u); quadraticTo(20.1f * u, 8.2f * u, 20 * u, 10 * u)
                    moveTo(5 * u, 17 * u); quadraticTo(3.9f * u, 15.8f * u, 4 * u, 14 * u)
                }
                drawPath(p, tint, style = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            LumaIcon.Flash, LumaIcon.FlashOff -> {
                val u = w / 24f
                val p = Path().apply {
                    moveTo(13 * u, 2 * u); lineTo(4 * u, 14 * u); relativeLineTo(7 * u, 0f)
                    relativeLineTo(-1 * u, 8 * u); relativeLineTo(10 * u, -13 * u); relativeLineTo(-7 * u, 0f); close()
                }
                drawPath(p, tint, style = Stroke(width = 1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            LumaIcon.Plus, LumaIcon.Add -> { line(0.5f, 0.2f, 0.5f, 0.8f); line(0.2f, 0.5f, 0.8f, 0.5f) }
            LumaIcon.Minus -> line(0.2f, 0.5f, 0.8f, 0.5f)
            LumaIcon.Close -> { line(0.22f, 0.22f, 0.78f, 0.78f); line(0.78f, 0.22f, 0.22f, 0.78f) }
            LumaIcon.Back -> { line(0.65f, 0.15f, 0.3f, 0.5f); line(0.3f, 0.5f, 0.65f, 0.85f) }
            LumaIcon.Share -> {
                drawCircle(tint, w * 0.11f, Offset(w * 0.25f, h * 0.5f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.75f, h * 0.22f), style = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.75f, h * 0.78f), style = stroke)
                line(0.34f, 0.45f, 0.66f, 0.27f); line(0.34f, 0.55f, 0.66f, 0.73f)
            }
            LumaIcon.Save -> { line(0.5f, 0.12f, 0.5f, 0.66f); line(0.3f, 0.48f, 0.5f, 0.68f); line(0.7f, 0.48f, 0.5f, 0.68f); line(0.2f, 0.86f, 0.8f, 0.86f) }
            LumaIcon.Grid -> {
                drawRect(tint, Offset(w * 0.15f, h * 0.15f), Size(w * 0.7f, h * 0.7f), style = stroke)
                line(0.383f, 0.15f, 0.383f, 0.85f); line(0.617f, 0.15f, 0.617f, 0.85f)
                line(0.15f, 0.383f, 0.85f, 0.383f); line(0.15f, 0.617f, 0.85f, 0.617f)
            }
            LumaIcon.Play -> drawPath(Path().apply { moveTo(w * 0.3f, h * 0.18f); lineTo(w * 0.8f, h * 0.5f); lineTo(w * 0.3f, h * 0.82f); close() }, tint)
            LumaIcon.Retry -> {
                drawArc(tint, 40f, 280f, false, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), style = stroke)
                line(0.8f, 0.1f, 0.8f, 0.33f); line(0.8f, 0.33f, 0.58f, 0.33f)
            }
            LumaIcon.Check -> { line(0.2f, 0.52f, 0.43f, 0.74f); line(0.43f, 0.74f, 0.82f, 0.28f) }
            LumaIcon.Camera -> {
                drawRoundRect(tint, Offset(w * 0.13f, h * 0.26f), Size(w * 0.74f, h * 0.55f),
                    androidx.compose.ui.geometry.CornerRadius(w * 0.12f), style = stroke)
                drawCircle(tint, w * 0.15f, Offset(w * 0.5f, h * 0.54f), style = stroke)
                line(0.37f, 0.26f, 0.41f, 0.15f)
                line(0.41f, 0.15f, 0.59f, 0.15f)
                line(0.59f, 0.15f, 0.63f, 0.26f)
            }
            LumaIcon.Moments -> {
                drawCircle(tint, w * 0.36f, center, style = stroke)
                line(0.5f, 0.29f, 0.5f, 0.51f)
                line(0.5f, 0.51f, 0.65f, 0.6f)
            }
            LumaIcon.Person -> {
                drawCircle(tint, w * 0.16f, Offset(w * 0.5f, h * 0.31f), style = stroke)
                drawArc(tint, 180f, 180f, false, Offset(w * 0.17f, h * 0.58f), Size(w * 0.66f, h * 0.5f), style = stroke)
            }
            LumaIcon.Settings -> {
                // 使用 32 个极坐标采样点绘制 8 齿齿轮外轮廓
                val teeth = Path().apply {
                    for (i in 0 until 32) {
                        val angle = (i - 0.5) * PI / 16
                        val radius = if (i % 4 < 2) 0.42f else 0.33f
                        val x = center.x + w * radius * cos(angle).toFloat()
                        val y = center.y + h * radius * sin(angle).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(teeth, tint, style = stroke)
                drawCircle(tint, w * 0.13f, center, style = stroke)
            }
            LumaIcon.Edit -> {
                val u = w / 24f
                val p = Path().apply {
                    moveTo(4f * u, 20f * u)
                    lineTo(8.5f * u, 19f * u)
                    lineTo(19.5f * u, 8f * u)
                    lineTo(16f * u, 4.5f * u)
                    lineTo(5f * u, 15.5f * u)
                    close()
                }
                drawPath(p, tint, style = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                line(13.5f / 24f, 7f / 24f, 17f / 24f, 10.5f / 24f)
            }
        }
    }
}

/** 深色界面上使用的 40dp 圆形图标按钮（对应原型中的 `.ibtn`）。 */
@Composable
fun LumaIconButton(
    icon: LumaIcon,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = LumaColors.IconBgDark,
    tint: Color = Color.White,
) {
    Box(
        modifier
            .size(LumaDims.IconButton)
            .clip(CircleShape)
            .background(background)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { LumaIconGlyph(icon, tint) }
}
