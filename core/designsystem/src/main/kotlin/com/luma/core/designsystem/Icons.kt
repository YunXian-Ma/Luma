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

enum class LumaIcon { Gallery, More, Flip, Flash, FlashOff, Plus, Minus, Close, Back, Share, Save, Grid, Add, Play, Retry, Check }

/** Small stroke icon set drawn on Canvas so the app needs no icon font or extra dependency. */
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
            LumaIcon.Gallery -> {
                val r = w * 0.34f
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.12f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
                drawRoundRect(tint, Offset(w * 0.54f, h * 0.12f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.54f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
                drawRoundRect(tint, Offset(w * 0.54f, h * 0.54f), Size(r, r), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), stroke)
            }
            LumaIcon.More -> listOf(0.2f, 0.5f, 0.8f).forEach { drawCircle(tint, w * 0.075f, Offset(w * it, h * 0.5f)) }
            LumaIcon.Flip -> {
                val p = Path().apply {
                    moveTo(w * 0.15f, h * 0.4f); lineTo(w * 0.15f, h * 0.3f); quadraticTo(w * 0.15f, h * 0.2f, w * 0.25f, h * 0.2f); lineTo(w * 0.8f, h * 0.2f)
                    moveTo(w * 0.68f, h * 0.08f); lineTo(w * 0.82f, h * 0.2f); lineTo(w * 0.68f, h * 0.32f)
                    moveTo(w * 0.85f, h * 0.6f); lineTo(w * 0.85f, h * 0.7f); quadraticTo(w * 0.85f, h * 0.8f, w * 0.75f, h * 0.8f); lineTo(w * 0.2f, h * 0.8f)
                    moveTo(w * 0.32f, h * 0.68f); lineTo(w * 0.18f, h * 0.8f); lineTo(w * 0.32f, h * 0.92f)
                }
                drawPath(p, tint, style = stroke)
            }
            LumaIcon.Flash, LumaIcon.FlashOff -> {
                val p = Path().apply {
                    moveTo(w * 0.58f, h * 0.06f); lineTo(w * 0.24f, h * 0.55f); lineTo(w * 0.48f, h * 0.55f)
                    lineTo(w * 0.42f, h * 0.94f); lineTo(w * 0.76f, h * 0.43f); lineTo(w * 0.52f, h * 0.43f); close()
                }
                drawPath(p, tint, style = if (icon == LumaIcon.Flash) androidx.compose.ui.graphics.drawscope.Fill else stroke)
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
        }
    }
}

/** 40dp circular icon button used on dark surfaces (`.ibtn` in the prototype). */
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
