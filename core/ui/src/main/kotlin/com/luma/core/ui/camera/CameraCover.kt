package com.luma.core.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import kotlin.math.cos
import kotlin.math.sin

/** Quiet studio palette shared by every cover: graphite, brushed metal, ivory paper and a little brass. */
private object Studio {
    val Graphite = Color(0xFF1B1D20)
    val Steel = Color(0xFF8C9199)
    val SteelDark = Color(0xFF2A2C30)
    val Brass = Color(0xFFC9A86A)
    val BrassDeep = Color(0xFF7A6136)
    val Ivory = Color(0xFFEFE9DD)
    val IvoryShade = Color(0xFFD6CDBC)
    val Paper = Color(0xFF2B2926)
    val PaperDeep = Color(0xFF151413)
}

private enum class Art { Lens, Cutout, Grid, Film }

private enum class Glass(val rim: Color, val deep: Color) {
    Cool(Color(0xFF34486A), Color(0xFF0E1624)),
    Amber(Color(0xFF6A4A26), Color(0xFF1C130A)),
}

private data class CoverStyle(val art: Art, val glass: Glass = Glass.Cool, val tally: Boolean = false)

private fun styleOf(cam: CameraProfile): CoverStyle = when (cam.key) {
    BuiltInCameraKey.NATIVE -> CoverStyle(Art.Lens)
    BuiltInCameraKey.CUTOUT -> CoverStyle(Art.Cutout)
    BuiltInCameraKey.NINE_GRID -> CoverStyle(Art.Grid)
    BuiltInCameraKey.GIF -> CoverStyle(Art.Film)
    else -> when (cam.kind) {
        CameraKind.STANDARD -> CoverStyle(Art.Lens)
        CameraKind.EFFECT -> CoverStyle(Art.Lens, Glass.Amber)
        CameraKind.VIDEO -> CoverStyle(Art.Lens, tally = true)
        CameraKind.AI -> CoverStyle(Art.Cutout)
        CameraKind.SPLIT -> CoverStyle(Art.Grid)
        CameraKind.GIF -> CoverStyle(Art.Film)
    }
}

/** Full-bleed dial cover, painted so it can be clipped to a circle of any size. */
@Composable
internal fun CameraCover(camera: CameraProfile, modifier: Modifier = Modifier) {
    val style = styleOf(camera)
    Canvas(modifier) {
        when (style.art) {
            Art.Lens -> drawLens(style.glass, style.tally)
            Art.Cutout -> drawPaperCutout()
            Art.Grid -> drawPrintGrid()
            Art.Film -> drawFilmStrip()
        }
    }
}

/** Dial slot that opens the custom-camera flow: a plus milled into brushed graphite. */
@Composable
internal fun AddCover(modifier: Modifier = Modifier) {
    Canvas(modifier) { drawEngravedPlus() }
}

private fun DrawScope.brushedMetal(dark: Color, light: Color) {
    drawRect(Brush.sweepGradient(listOf(dark, light, dark, light.copy(alpha = 0.7f), dark, light, dark), center))
    val u = size.minDimension
    var r = u * 0.08f
    while (r < u * 0.75f) {
        drawCircle(Color.White.copy(alpha = 0.025f), r, center, style = Stroke(u * 0.004f))
        r += u * 0.035f
    }
}

private fun DrawScope.vignette() {
    drawRect(
        Brush.radialGradient(
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.45f),
            center = center,
            radius = size.maxDimension * 0.72f,
        ),
    )
}

/** Front of a prime lens: brushed barrel, knurled focus ring, coated glass with soft reflections. */
private fun DrawScope.drawLens(glass: Glass, tally: Boolean) {
    val u = size.minDimension
    val c = center
    brushedMetal(Studio.SteelDark, Studio.Steel)
    drawCircle(Studio.Graphite, u * 0.43f, c)
    for (i in 0 until 60) {
        val a = Math.toRadians(i * 6.0)
        val inner = u * 0.395f
        val outer = u * 0.43f
        drawLine(
            Color.Black.copy(alpha = 0.55f),
            Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
            Offset(c.x + (cos(a) * outer).toFloat(), c.y + (sin(a) * outer).toFloat()),
            u * 0.008f,
        )
    }
    drawCircle(Color(0xFF0B0C0E), u * 0.37f, c)
    drawCircle(Studio.Brass.copy(alpha = 0.55f), u * 0.345f, c, style = Stroke(u * 0.006f))
    drawCircle(
        Brush.radialGradient(
            0f to glass.rim,
            0.55f to glass.deep,
            1f to Color(0xFF040506),
            center = c + Offset(-u * 0.06f, -u * 0.07f),
            radius = u * 0.34f,
        ),
        u * 0.31f,
        c,
    )
    drawCircle(Color.White.copy(alpha = 0.07f), u * 0.22f, c, style = Stroke(u * 0.01f))
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF1A2232), Color(0xFF050608)), c, u * 0.13f),
        u * 0.13f,
        c,
    )
    val arc = u * 0.25f
    drawArc(
        Color.White.copy(alpha = 0.32f), 200f, 55f, false,
        Offset(c.x - arc, c.y - arc), Size(arc * 2, arc * 2),
        style = Stroke(u * 0.022f, cap = StrokeCap.Round),
    )
    drawCircle(Color.White.copy(alpha = 0.75f), u * 0.022f, c + Offset(-u * 0.1f, -u * 0.12f))
    drawCircle(Color(0xFFFFB86B).copy(alpha = 0.35f), u * 0.05f, c + Offset(u * 0.11f, u * 0.1f))
    drawCircle(Color(0xFF7FE0C8).copy(alpha = 0.18f), u * 0.035f, c + Offset(u * 0.04f, u * 0.15f))
    if (tally) drawCircle(Color(0xFFE0483E), u * 0.035f, c + Offset(u * 0.3f, -u * 0.3f))
    vignette()
}

/** A head-and-shoulders portrait cut from ivory paper, lifted off charcoal card with a dashed cut line. */
private fun DrawScope.drawPaperCutout() {
    val u = size.minDimension
    val c = center
    drawRect(Brush.radialGradient(listOf(Studio.Paper, Studio.PaperDeep), c + Offset(-u * 0.1f, -u * 0.15f), u * 0.8f))
    val headR = u * 0.15f
    val head = Offset(c.x, c.y - u * 0.1f)
    val body = Path().apply {
        moveTo(c.x - u * 0.42f, size.height + u * 0.05f)
        cubicTo(c.x - u * 0.4f, c.y + u * 0.14f, c.x - u * 0.2f, c.y + u * 0.08f, c.x - u * 0.07f, c.y + u * 0.06f)
        lineTo(c.x + u * 0.07f, c.y + u * 0.06f)
        cubicTo(c.x + u * 0.2f, c.y + u * 0.08f, c.x + u * 0.4f, c.y + u * 0.14f, c.x + u * 0.42f, size.height + u * 0.05f)
        close()
    }
    translate(u * 0.025f, u * 0.035f) {
        drawCircle(Color.Black.copy(alpha = 0.45f), headR, head)
        drawPath(body, Color.Black.copy(alpha = 0.45f))
    }
    val paper = Brush.linearGradient(listOf(Studio.Ivory, Studio.IvoryShade), Offset(c.x - u * 0.3f, 0f), Offset(c.x + u * 0.3f, size.height))
    drawPath(body, paper)
    drawCircle(paper, headR, head)
    val cut = Stroke(u * 0.008f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * 0.025f, u * 0.018f)))
    drawCircle(Studio.Brass.copy(alpha = 0.8f), headR + u * 0.035f, head, style = cut)
    vignette()
}

/** Nine small prints laid out 3 × 3 on dark linen. */
private fun DrawScope.drawPrintGrid() {
    val u = size.minDimension
    val c = center
    drawRect(Brush.radialGradient(listOf(Color(0xFF2A2825), Color(0xFF121110)), c, u * 0.8f))
    val tones = listOf(
        Color(0xFF8DA7B0) to Color(0xFF3E5A63),
        Color(0xFFD9C3A0) to Color(0xFF8C7454),
        Color(0xFF8A9468) to Color(0xFF3C4430),
        Color(0xFFC79A7A) to Color(0xFF5E3F33),
        Color(0xFFB9B7B0) to Color(0xFF55534E),
        Color(0xFF6F8C86) to Color(0xFF26363A),
        Color(0xFFE0B178) to Color(0xFF7C4E2A),
        Color(0xFF9CA6B5) to Color(0xFF3A4252),
        Color(0xFFA7A07E) to Color(0xFF4D4936),
    )
    val span = u * 0.66f
    val gap = u * 0.022f
    val tile = (span - gap * 2) / 3
    val left = c.x - span / 2
    val top = c.y - span / 2
    for (i in 0 until 9) {
        val x = left + (i % 3) * (tile + gap)
        val y = top + (i / 3) * (tile + gap)
        drawRect(Color.Black.copy(alpha = 0.4f), Offset(x + u * 0.008f, y + u * 0.012f), Size(tile, tile))
        drawRect(Studio.Ivory, Offset(x, y), Size(tile, tile))
        val border = u * 0.012f
        val (sky, ground) = tones[i]
        drawRect(
            Brush.verticalGradient(listOf(sky, ground), y + border, y + tile - border),
            Offset(x + border, y + border),
            Size(tile - border * 2, tile - border * 2),
        )
    }
    vignette()
}

/** A strip of amber negative crossing the frame; the same subject drifts across three frames. */
private fun DrawScope.drawFilmStrip() {
    val u = size.minDimension
    val c = center
    drawRect(Brush.radialGradient(listOf(Color(0xFF2A211A), Color(0xFF100D0B)), c, u * 0.8f))
    rotate(-18f, c) {
        val h = u * 0.5f
        val top = c.y - h / 2
        val left = c.x - u
        drawRect(Color(0xFF3A2614), Offset(left, top), Size(u * 2, h))
        val hole = u * 0.045f
        var x = left + hole
        while (x < c.x + u) {
            drawRoundRect(Color(0xFF0E0A07), Offset(x, top + u * 0.025f), Size(hole, hole * 0.8f), CornerRadius(hole * 0.2f))
            drawRoundRect(Color(0xFF0E0A07), Offset(x, top + h - u * 0.025f - hole * 0.8f), Size(hole, hole * 0.8f), CornerRadius(hole * 0.2f))
            x += hole * 2f
        }
        val frameH = h - u * 0.16f
        val frameW = frameH * 1.2f
        val frameTop = top + u * 0.08f
        for (i in -1..1) {
            val fx = c.x + i * (frameW + u * 0.04f) - frameW / 2
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFE6AE62), Color(0xFF8A4A22)), frameTop, frameTop + frameH),
                Offset(fx, frameTop),
                Size(frameW, frameH),
            )
            drawCircle(Color(0xFFFFE3B0).copy(alpha = 0.9f), frameH * 0.16f, Offset(fx + frameW * (0.3f + 0.2f * (i + 1)), frameTop + frameH * 0.45f))
            drawRect(Color(0xFF5A2E16).copy(alpha = 0.7f), Offset(fx, frameTop + frameH * 0.72f), Size(frameW, frameH * 0.28f))
        }
    }
    drawRect(Brush.radialGradient(listOf(Color(0xFFFF9A4A).copy(alpha = 0.35f), Color.Transparent), Offset(size.width * 0.85f, size.height * 0.1f), u * 0.55f))
    vignette()
}

private fun DrawScope.drawEngravedPlus() {
    val u = size.minDimension
    val c = center
    brushedMetal(Color(0xFF1E2023), Color(0xFF45484E))
    val arm = u * 0.17f
    val w = u * 0.065f
    fun plus(color: Color, offset: Offset) {
        drawLine(color, c + offset + Offset(-arm, 0f), c + offset + Offset(arm, 0f), w, StrokeCap.Round)
        drawLine(color, c + offset + Offset(0f, -arm), c + offset + Offset(0f, arm), w, StrokeCap.Round)
    }
    plus(Studio.Brass, Offset(u * 0.006f, u * 0.006f))
    plus(Studio.BrassDeep, Offset.Zero)
    plus(Color(0xFF101113), Offset(-u * 0.004f, -u * 0.004f))
    drawCircle(Studio.Brass.copy(alpha = 0.35f), u * 0.3f, c, style = Stroke(u * 0.005f))
    vignette()
}
