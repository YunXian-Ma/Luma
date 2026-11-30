package com.luma.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.luma.core.model.camera.EffectConfig
import kotlin.random.Random

/**
 * CPU renderer for parameter cameras. [colorMatrix] is shared with the live preview
 * (Compose ColorFilter), so preview and saved photos use the same colour math.
 */
object EffectRenderer {

    /** 4x5 row-major colour matrix: contrast, brightness, saturation, temperature and fade. */
    fun colorMatrix(c: EffectConfig): FloatArray {
        val sat = ColorMatrix().apply { setSaturation(c.saturation) }
        val contrast = c.contrast
        val translate = (1f - contrast) * 127.5f + c.brightness * 255f + c.fade * 28f
        val con = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val t = c.temperature
        val temp = ColorMatrix(
            floatArrayOf(
                1f + 0.18f * t, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f - 0.22f * t, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val k = 1f - 0.12f * c.fade
        val fadeLift = ColorMatrix(
            floatArrayOf(
                k, 0f, 0f, 0f, 0f,
                0f, k, 0f, 0f, 0f,
                0f, 0f, k, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val m = ColorMatrix()
        m.postConcat(sat)
        m.postConcat(temp)
        m.postConcat(con)
        m.postConcat(fadeLift)
        return m.array
    }

    /** Returns a new bitmap; the source (original) is never modified. */
    fun apply(src: Bitmap, config: EffectConfig, seed: Long = 7L): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(colorMatrix(config)))
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        if (config.vignette > 0f) drawVignette(canvas, out.width, out.height, config.vignette)
        if (config.grain > 0f) drawGrain(out, config.grain, seed)
        return out
    }

    private fun drawVignette(canvas: Canvas, w: Int, h: Int, strength: Float) {
        val radius = kotlin.math.hypot(w / 2f, h / 2f)
        val alpha = (strength * 200).toInt().coerceIn(0, 255)
        val p = Paint().apply {
            shader = RadialGradient(
                w / 2f, h / 2f, radius,
                intArrayOf(0x00000000, 0x00000000, alpha shl 24),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    private fun drawGrain(bmp: Bitmap, amount: Float, seed: Long) {
        val w = bmp.width
        val h = bmp.height
        val rnd = Random(seed)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val range = (amount * 40).toInt().coerceAtLeast(1)
        for (i in px.indices) {
            val n = rnd.nextInt(-range, range + 1)
            val p = px[i]
            val r = (((p shr 16) and 0xFF) + n).coerceIn(0, 255)
            val g = (((p shr 8) and 0xFF) + n).coerceIn(0, 255)
            val b = ((p and 0xFF) + n).coerceIn(0, 255)
            px[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }
}
