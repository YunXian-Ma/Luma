package com.luma.core.creation.assets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.luma.core.creation.tools.AssetProcessingService
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.model.camera.AssetKind
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Mock asset adapter: draws deterministic procedural art with Canvas instead of calling an image model. */
class ProceduralAssetService : AssetProcessingService {
    override val adapterKey = "procedural"

    override suspend fun generate(spec: AssetSpec, prompt: String): Bitmap = withContext(Dispatchers.Default) {
        val palette = paletteFor(spec.style)
        // Seeding on the spec itself (not the prompt) keeps repeated generate() calls for an
        // identical spec pixel-for-pixel reproducible, as required by the mock contract.
        val random = Random(spec.hashCode())
        val bitmap = Bitmap.createBitmap(spec.width, spec.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        when (spec.kind) {
            AssetKind.BACKGROUND -> drawBackground(canvas, spec, palette, random)
            AssetKind.DECORATION -> drawDecoration(canvas, spec, palette, random)
            AssetKind.GLOW_TEXTURE -> drawGlowTexture(canvas, spec, palette)
        }
        bitmap
    }
}

private data class Palette(val primary: Int, val secondary: Int, val accent: Int)

private val PALETTE_SAKURA = Palette(primary = 0xFFFFE4EC.toInt(), secondary = 0xFFFFC1D9.toInt(), accent = 0xFFFF6F96.toInt())
private val PALETTE_NEON = Palette(primary = 0xFF1A0033.toInt(), secondary = 0xFF33004D.toInt(), accent = 0xFF00F5FF.toInt())
private val PALETTE_ENERGY = Palette(primary = 0xFFFF6B00.toInt(), secondary = 0xFFFFD500.toInt(), accent = 0xFFFFFFFF.toInt())
private val PALETTE_FILM = Palette(primary = 0xFF2B2B2B.toInt(), secondary = 0xFF5C5248.toInt(), accent = 0xFFD8C9A3.toInt())
private val PALETTE_PASTEL = Palette(primary = 0xFFE8F4FF.toInt(), secondary = 0xFFFFF4E0.toInt(), accent = 0xFFFFFFFF.toInt())

private fun paletteFor(style: String): Palette {
    val lower = style.lowercase()
    return when {
        "sakura" in lower -> PALETTE_SAKURA
        "neon" in lower -> PALETTE_NEON
        "energy" in lower -> PALETTE_ENERGY
        "film" in lower -> PALETTE_FILM
        else -> PALETTE_PASTEL
    }
}

private fun withAlpha(color: Int, alpha: Int): Int = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

private fun drawBackground(canvas: Canvas, spec: AssetSpec, palette: Palette, random: Random) {
    val w = spec.width.toFloat()
    val h = spec.height.toFloat()
    val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, w, h, palette.primary, palette.secondary, Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, w, h, gradientPaint)

    // Light spots ("bokeh"): semi-transparent accent circles composited over the opaque
    // gradient stay opaque, so this never breaks the background's full-opacity contract.
    val spotCount = 5 + random.nextInt(4)
    repeat(spotCount) {
        val cx = random.nextFloat() * w
        val cy = random.nextFloat() * h
        val radius = minOf(w, h) * (0.08f + random.nextFloat() * 0.12f)
        val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(withAlpha(palette.accent, 140), withAlpha(palette.accent, 0)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, radius, spotPaint)
    }
}

private fun drawDecoration(canvas: Canvas, spec: AssetSpec, palette: Palette, random: Random) {
    val w = spec.width.toFloat()
    val h = spec.height.toFloat()
    val isSakura = "sakura" in spec.style.lowercase()
    val shapeCount = 6 + random.nextInt(5)
    repeat(shapeCount) {
        val cx = random.nextFloat() * w
        val cy = random.nextFloat() * h
        val size = minOf(w, h) * (0.08f + random.nextFloat() * 0.1f)
        val rotation = random.nextFloat() * 360f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isSakura) palette.accent else palette.secondary
            style = Paint.Style.FILL
        }
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotation)
        canvas.drawPath(if (isSakura) petalPath(size) else sparkPath(size), paint)
        canvas.restore()
    }
}

/** A single cherry-blossom petal: two symmetric curves meeting at a point on each end. */
private fun petalPath(size: Float): Path = Path().apply {
    moveTo(0f, -size)
    cubicTo(size * 0.6f, -size * 0.6f, size * 0.6f, size * 0.6f, 0f, size)
    cubicTo(-size * 0.6f, size * 0.6f, -size * 0.6f, -size * 0.6f, 0f, -size)
    close()
}

/** A four-pointed spark/star used for non-sakura decorations. */
private fun sparkPath(size: Float): Path = Path().apply {
    moveTo(0f, -size)
    lineTo(size * 0.25f, -size * 0.25f)
    lineTo(size, 0f)
    lineTo(size * 0.25f, size * 0.25f)
    lineTo(0f, size)
    lineTo(-size * 0.25f, size * 0.25f)
    lineTo(-size, 0f)
    lineTo(-size * 0.25f, -size * 0.25f)
    close()
}

private fun drawGlowTexture(canvas: Canvas, spec: AssetSpec, palette: Palette) {
    val w = spec.width.toFloat()
    val h = spec.height.toFloat()
    // Opaque black base; the radial gradient fades to fully transparent before the edges,
    // so corners stay pure opaque black while the center glows with the accent color.
    canvas.drawColor(Color.BLACK)
    val radius = minOf(w, h) * 0.45f
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            w / 2f, h / 2f, radius,
            intArrayOf(withAlpha(palette.accent, 255), withAlpha(palette.accent, 0)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, w, h, glowPaint)
}
