package com.luma.core.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.luma.core.designsystem.CameraCoverArt
import com.luma.core.designsystem.CameraCoverImage
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile

private enum class Glyph { Lens, Film, Grid, Play, Record, Sparkle, Person }

private data class CoverStyle(val top: Color, val bottom: Color, val glyph: Glyph)

private fun styleOf(cam: CameraProfile): CoverStyle = when (cam.key) {
    BuiltInCameraKey.NATIVE -> CoverStyle(Color(0xFF59677A), Color(0xFF1C2028), Glyph.Lens)
    BuiltInCameraKey.CUTOUT -> CoverStyle(Color(0xFF67D4C0), Color(0xFF16423D), Glyph.Person)
    BuiltInCameraKey.NINE_GRID -> CoverStyle(Color(0xFF6C8CFF), Color(0xFF1E2B66), Glyph.Grid)
    BuiltInCameraKey.GIF -> CoverStyle(Color(0xFFB07CFF), Color(0xFF34205E), Glyph.Play)
    else -> when (cam.kind) {
        CameraKind.AI -> CoverStyle(Color(0xFF67D4C0), Color(0xFF16423D), Glyph.Sparkle)
        CameraKind.GIF -> CoverStyle(Color(0xFFB07CFF), Color(0xFF34205E), Glyph.Play)
        CameraKind.SPLIT -> CoverStyle(Color(0xFF6C8CFF), Color(0xFF1E2B66), Glyph.Grid)
        CameraKind.VIDEO -> CoverStyle(Color(0xFFE5646A), Color(0xFF4A1519), Glyph.Record)
        CameraKind.EFFECT -> CoverStyle(Color(0xFFD9A066), Color(0xFF4F3320), Glyph.Film)
        CameraKind.STANDARD -> CoverStyle(Color(0xFF59677A), Color(0xFF1C2028), Glyph.Lens)
    }
}

private fun artOf(cam: CameraProfile): CameraCoverArt? = when (cam.key) {
    BuiltInCameraKey.NATIVE -> CameraCoverArt.Native
    BuiltInCameraKey.CUTOUT -> CameraCoverArt.Cutout
    BuiltInCameraKey.NINE_GRID -> CameraCoverArt.NineGrid
    BuiltInCameraKey.GIF -> CameraCoverArt.Gif
    else -> null
}

/** Dial cover: built-in cameras use cover art; custom cameras get a gradient and a small line glyph. */
@Composable
internal fun CameraCover(camera: CameraProfile, modifier: Modifier = Modifier) {
    val art = artOf(camera)
    if (art != null) {
        CameraCoverImage(art, modifier.fillMaxSize())
        return
    }
    val style = styleOf(camera)
    Box(modifier.background(Brush.linearGradient(listOf(style.top, style.bottom), Offset.Zero, Offset(120f, 160f)))) {
        Canvas(Modifier.matchParentSize()) { drawGlyph(style.glyph) }
    }
}

private fun DrawScope.drawGlyph(glyph: Glyph) {
    val u = size.minDimension
    val c = Offset(size.width / 2, size.height / 2)
    val ink = Color.White.copy(alpha = 0.88f)
    val sw = u * 0.045f
    val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (glyph) {
        Glyph.Lens -> {
            drawCircle(ink, u * 0.25f, c, style = stroke)
            drawCircle(ink.copy(alpha = 0.55f), u * 0.12f, c, style = stroke)
            drawCircle(ink, u * 0.03f, Offset(c.x + u * 0.1f, c.y - u * 0.1f))
        }
        Glyph.Film -> {
            val w = u * 0.5f
            val h = u * 0.36f
            drawRoundRect(ink, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(u * 0.04f), stroke)
            for (i in 0..2) {
                val x = c.x - w / 2 + w * (0.2f + 0.3f * i)
                drawCircle(ink, u * 0.018f, Offset(x, c.y - h / 2 - u * 0.06f))
                drawCircle(ink, u * 0.018f, Offset(x, c.y + h / 2 + u * 0.06f))
            }
            drawCircle(ink.copy(alpha = 0.55f), u * 0.08f, c, style = stroke)
        }
        Glyph.Grid -> {
            val s = u * 0.44f
            val left = c.x - s / 2
            val top = c.y - s / 2
            drawRoundRect(ink, Offset(left, top), Size(s, s), CornerRadius(u * 0.04f), stroke)
            for (i in 1..2) {
                drawLine(ink, Offset(left + s * i / 3, top), Offset(left + s * i / 3, top + s), sw, StrokeCap.Round)
                drawLine(ink, Offset(left, top + s * i / 3), Offset(left + s, top + s * i / 3), sw, StrokeCap.Round)
            }
        }
        Glyph.Play -> {
            val r = u * 0.2f
            drawCircle(ink, u * 0.28f, c, style = stroke)
            drawPath(
                Path().apply {
                    moveTo(c.x - r * 0.5f, c.y - r)
                    lineTo(c.x + r * 0.9f, c.y)
                    lineTo(c.x - r * 0.5f, c.y + r)
                    close()
                },
                ink,
            )
        }
        Glyph.Record -> {
            drawCircle(ink, u * 0.27f, c, style = stroke)
            drawCircle(ink, u * 0.13f, c)
        }
        Glyph.Person -> {
            // Head and shoulders inside a cutout frame.
            drawCircle(ink, u * 0.1f, Offset(c.x, c.y - u * 0.09f), style = stroke)
            drawArc(
                ink, 200f, 140f, false,
                Offset(c.x - u * 0.2f, c.y + u * 0.04f), Size(u * 0.4f, u * 0.34f),
                style = stroke,
            )
            drawRoundRect(
                ink.copy(alpha = 0.55f), Offset(c.x - u * 0.27f, c.y - u * 0.27f), Size(u * 0.54f, u * 0.54f),
                CornerRadius(u * 0.08f), style = Stroke(width = sw * 0.8f, cap = StrokeCap.Round),
            )
        }
        Glyph.Sparkle -> {
            val r = u * 0.26f
            val k = r * 0.28f
            drawPath(
                Path().apply {
                    moveTo(c.x, c.y - r)
                    quadraticTo(c.x + k, c.y - k, c.x + r, c.y)
                    quadraticTo(c.x + k, c.y + k, c.x, c.y + r)
                    quadraticTo(c.x - k, c.y + k, c.x - r, c.y)
                    quadraticTo(c.x - k, c.y - k, c.x, c.y - r)
                    close()
                },
                ink,
            )
        }
    }
}

/** Dial slot that opens the custom-camera flow. */
@Composable
internal fun AddCover(modifier: Modifier = Modifier) {
    CameraCoverImage(CameraCoverArt.Add, modifier.fillMaxSize())
}