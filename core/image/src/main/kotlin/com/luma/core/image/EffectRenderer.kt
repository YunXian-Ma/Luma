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
 * 参数型相机的 CPU 滤镜渲染器。[colorMatrix] 与实时取景预览（Compose ColorFilter）共用，
 * 从而保证预览效果与最终保存成片使用完全一致的色彩数学模型。
 */
object EffectRenderer {

    /** 生成 4×5 行主序颜色矩阵，依次串联饱和度、色温、对比度/亮度与褪色（Fade）效果。 */
    fun colorMatrix(c: EffectConfig): FloatArray {
        val sat = ColorMatrix().apply { setSaturation(c.saturation) }
        val contrast = c.contrast
        // 对比度以中间灰 127.5 为支点缩放，并叠加亮度与褪色黑场抬升偏移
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

    /** 将滤镜配置应用到 [src] 并返回新的 ARGB_8888 位图；绝不修改原图。 */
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

    /** 通过径向渐变在四角叠加暗角（Vignette）。 */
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

    /** 按固定随机种子为全图像素添加胶片颗粒噪点。 */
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
