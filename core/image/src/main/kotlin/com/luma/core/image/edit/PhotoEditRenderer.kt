package com.luma.core.image.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.luma.core.image.workflow.Gaussian
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.model.edit.EditFilterPreset
import com.luma.core.model.edit.PhotoEditParams
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 非破坏性照片编辑渲染管线，依次执行 4 个阶段：
 * 1. 几何变换（90° 旋转、水平翻转、水平校正、基于 Matrix.setPolyToPoly 的透视梯形校正、归一化裁剪）
 * 2. 曝光与色彩调节（亮度、对比度、饱和度、色温、色调）
 * 3. 预设滤镜与 3D LUT 调色（含预设暗角）
 * 4. 虚化与景深（基于 SubjectSegmenter 遮罩的人像背景虚化、局部清晰虚化、径向变焦虚化）
 */
object PhotoEditRenderer {

    /** 按管线顺序将 [params] 渲染到 [source] 副本上，返回全新的 ARGB_8888 位图（不修改原图）。 */
    fun render(
        source: Bitmap,
        params: PhotoEditParams,
        portraitMatte: Bitmap? = null,
    ): Bitmap {
        var current = applyGeometry(source, params)
        // 确保后续原地滤镜/像素修改操作在独立的可变 ARGB_8888 位图上进行
        if (current === source) {
            current = source.copy(Bitmap.Config.ARGB_8888, true)
        } else if (!current.isMutable || current.config != Bitmap.Config.ARGB_8888) {
            val copy = current.copy(Bitmap.Config.ARGB_8888, true)
            current.recycle()
            current = copy
        }

        if (params.hasColorChanges) {
            val graded = applyColorAdjustments(current, params)
            if (graded !== current) {
                current.recycle()
                current = graded
            }
        }

        if (params.hasFilterChanges) {
            applyFilter(current, params)
        }

        if (params.hasBlurChanges) {
            val blurred = applyBlur(current, params, portraitMatte)
            if (blurred !== current) {
                current.recycle()
                current = blurred
            }
        }

        return current
    }

    /** 依次执行 90° 旋转、水平翻转、角度拉直（自动放大以防黑边）、透视梯形校正与归一化矩形裁剪。 */
    fun applyGeometry(source: Bitmap, params: PhotoEditParams): Bitmap {
        var current = source
        val turns = ((params.rotationQuarterTurns % 4) + 4) % 4
        if (turns != 0 || params.flipHorizontal) {
            val m = Matrix()
            if (turns != 0) m.postRotate(turns * 90f)
            if (params.flipHorizontal) m.postScale(-1f, 1f)
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, m, true)
            if (rotated !== current && current !== source) current.recycle()
            current = rotated
        }

        if (abs(params.straightenDeg) > 0.05f) {
            val w = current.width
            val h = current.height
            val rad = Math.toRadians(params.straightenDeg.toDouble())
            val cosA = abs(cos(rad)).toFloat()
            val sinA = abs(sin(rad)).toFloat()
            // 计算旋转后恰好铺满原矩形所需的最小等比放大系数，避免四角出现黑边
            val coverScale = max(cosA + (h.toFloat() / w) * sinA, (w.toFloat() / h) * sinA + cosA)

            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val m = Matrix().apply {
                postTranslate(-w / 2f, -h / 2f)
                postScale(coverScale, coverScale)
                postRotate(params.straightenDeg)
                postTranslate(w / 2f, h / 2f)
            }
            canvas.drawBitmap(current, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            if (current !== source) current.recycle()
            current = out
        }

        if (abs(params.perspectiveVertical) > 0.005f || abs(params.perspectiveHorizontal) > 0.005f) {
            val w = current.width.toFloat()
            val h = current.height.toFloat()
            val pv = params.perspectiveVertical.coerceIn(-1f, 1f) * 0.28f
            val ph = params.perspectiveHorizontal.coerceIn(-1f, 1f) * 0.28f
            // 将内缩后的梯形四角映射回完整矩形四角，实现水平/垂直透视矫正
            val srcPoly = floatArrayOf(
                max(0f, pv) * w, max(0f, ph) * h,
                w - max(0f, pv) * w, max(0f, -ph) * h,
                max(0f, -pv) * w, h - max(0f, ph) * h,
                w - max(0f, -pv) * w, h - max(0f, -ph) * h,
            )
            val dstPoly = floatArrayOf(
                0f, 0f,
                w, 0f,
                0f, h,
                w, h,
            )
            val m = Matrix().apply { setPolyToPoly(srcPoly, 0, dstPoly, 0, 4) }
            val out = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(current, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            if (current !== source) current.recycle()
            current = out
        }

        val left = params.cropLeft.coerceIn(0f, 0.98f)
        val top = params.cropTop.coerceIn(0f, 0.98f)
        val right = params.cropRight.coerceIn(left + 0.02f, 1f)
        val bottom = params.cropBottom.coerceIn(top + 0.02f, 1f)
        if (left > 0.001f || top > 0.001f || right < 0.999f || bottom < 0.999f) {
            val x = (left * current.width).roundToInt().coerceIn(0, current.width - 1)
            val y = (top * current.height).roundToInt().coerceIn(0, current.height - 1)
            val cw = ((right - left) * current.width).roundToInt().coerceIn(1, current.width - x)
            val ch = ((bottom - top) * current.height).roundToInt().coerceIn(1, current.height - y)
            val cropped = Bitmap.createBitmap(current, x, y, cw, ch)
            if (cropped !== current && current !== source) current.recycle()
            current = cropped
        }

        return current
    }

    /** 生成 4×5 行主序颜色矩阵：依次串联饱和度、白平衡（色温/色调）、对比度与亮度。 */
    fun colorMatrix(params: PhotoEditParams): FloatArray {
        val sat = ColorMatrix().apply { setSaturation(params.saturation.coerceIn(0f, 2f)) }
        val temp = params.temperature.coerceIn(-1f, 1f)
        val tint = params.tint.coerceIn(-1f, 1f)
        val wb = ColorMatrix(
            floatArrayOf(
                1f + 0.18f * temp + 0.10f * tint, 0f, 0f, 0f, 0f,
                0f, 1f - 0.14f * tint, 0f, 0f, 0f,
                0f, 0f, 1f - 0.22f * temp + 0.10f * tint, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val contrast = params.contrast.coerceIn(0.5f, 1.8f)
        val translate = (1f - contrast) * 127.5f + params.brightness.coerceIn(-1f, 1f) * 255f
        val conBright = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        return ColorMatrix().apply {
            postConcat(sat)
            postConcat(wb)
            postConcat(conBright)
        }.array
    }

    /** 将曝光与白平衡颜色矩阵绘制到新位图上。 */
    private fun applyColorAdjustments(source: Bitmap, params: PhotoEditParams): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(colorMatrix(params)))
        }
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /** 原地应用 3D LUT 预设调色及对应风格的暗角效果。 */
    private fun applyFilter(bitmap: Bitmap, params: PhotoEditParams) {
        val intensity = params.filterIntensity.coerceIn(0f, 1f)
        if (intensity <= 0.001f) return
        ColorLut3D.forPreset(params.filterPreset)?.apply(bitmap, intensity)
        val vignetteStrength = when (params.filterPreset) {
            EditFilterPreset.FILM -> 0.25f * intensity
            EditFilterPreset.VINTAGE -> 0.38f * intensity
            EditFilterPreset.BW -> 0.30f * intensity
            EditFilterPreset.CINEMA -> 0.22f * intensity
            else -> 0f
        }
        if (vignetteStrength > 0.01f) {
            val w = bitmap.width
            val h = bitmap.height
            val radius = hypot(w / 2f, h / 2f).coerceAtLeast(1f)
            val alpha = (vignetteStrength * 200f).roundToInt().coerceIn(0, 255)
            val paint = Paint().apply {
                shader = RadialGradient(
                    w / 2f, h / 2f, radius,
                    intArrayOf(0x00000000, 0x00000000, alpha shl 24),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            Canvas(bitmap).drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }
    }

    /** 根据虚化模式分发至人像背景虚化、局部焦外虚化或径向动感虚化。 */
    private fun applyBlur(
        source: Bitmap,
        params: PhotoEditParams,
        portraitMatte: Bitmap?,
    ): Bitmap {
        val strength = params.blurStrength.coerceIn(0f, 1f)
        if (strength <= 0.01f) return source
        return when (params.blurMode) {
            EditBlurMode.NONE -> source
            EditBlurMode.PORTRAIT_BG -> {
                val matte = portraitMatte ?: return source
                applyPortraitBackgroundBlur(source, matte, strength)
            }
            EditBlurMode.LOCAL -> applyLocalBlur(source, params, strength)
            EditBlurMode.RADIAL -> applyRadialBlur(source, params, strength)
        }
    }

    /** 使用人像分割遮罩的 Alpha 通道作为权重，在清晰前景与高斯模糊背景间逐行平滑混合。 */
    private fun applyPortraitBackgroundBlur(
        source: Bitmap,
        matte: Bitmap,
        strength: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val blurred = gaussianBlurBitmap(source, strength)
        val scaledMatte = if (matte.width == w && matte.height == h) {
            matte
        } else {
            Bitmap.createScaledBitmap(matte, w, h, true)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val srcRow = IntArray(w)
        val blurRow = IntArray(w)
        val matteRow = IntArray(w)
        val outRow = IntArray(w)
        try {
            for (y in 0 until h) {
                source.getPixels(srcRow, 0, w, 0, y, w, 1)
                blurred.getPixels(blurRow, 0, w, 0, y, w, 1)
                scaledMatte.getPixels(matteRow, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val alpha = smoothstep(0.15f, 0.85f, (matteRow[x] ushr 24) / 255f)
                    outRow[x] = lerpColor(blurRow[x], srcRow[x], alpha)
                }
                out.setPixels(outRow, 0, w, 0, y, w, 1)
            }
        } finally {
            blurred.recycle()
            if (scaledMatte !== matte) scaledMatte.recycle()
        }
        return out
    }

    /** 以焦点圆心为清晰区域，在内外半径之间通过 smoothstep 向外平滑过渡到高斯模糊。 */
    private fun applyLocalBlur(
        source: Bitmap,
        params: PhotoEditParams,
        strength: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val blurred = gaussianBlurBitmap(source, strength)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cx = params.blurCenterX.coerceIn(0f, 1f) * w
        val cy = params.blurCenterY.coerceIn(0f, 1f) * h
        val minSide = min(w, h).toFloat().coerceAtLeast(1f)
        val clearRadius = params.blurRadius.coerceIn(0.08f, 0.65f) * minSide
        val innerR = clearRadius * 0.6f
        val outerR = clearRadius * 1.45f

        val srcRow = IntArray(w)
        val blurRow = IntArray(w)
        val outRow = IntArray(w)
        try {
            for (y in 0 until h) {
                source.getPixels(srcRow, 0, w, 0, y, w, 1)
                blurred.getPixels(blurRow, 0, w, 0, y, w, 1)
                val dy = y - cy
                for (x in 0 until w) {
                    val dist = hypot(x - cx, dy)
                    val t = smoothstep(innerR, outerR, dist)
                    outRow[x] = lerpColor(srcRow[x], blurRow[x], t)
                }
                out.setPixels(outRow, 0, w, 0, y, w, 1)
            }
        } finally {
            blurred.recycle()
        }
        return out
    }

    /** 径向变焦模糊：沿像素到中心点的连线做多点收缩采样平均，边缘拉伸感随距离平方增强。 */
    private fun applyRadialBlur(
        source: Bitmap,
        params: PhotoEditParams,
        strength: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val cx = params.blurCenterX.coerceIn(0f, 1f) * w
        val cy = params.blurCenterY.coerceIn(0f, 1f) * h
        val maxDist = hypot(max(cx, w - cx), max(cy, h - cy)).coerceAtLeast(1f)
        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        val outPixels = IntArray(w * h)
        val samples = 10
        val zoomAmount = strength * 0.22f

        for (y in 0 until h) {
            val dy = y - cy
            val rowOffset = y * w
            for (x in 0 until w) {
                val dx = x - cx
                val distNorm = (hypot(dx, dy) / maxDist).coerceIn(0f, 1f)
                val span = zoomAmount * distNorm * distNorm
                if (span < 0.002f) {
                    outPixels[rowOffset + x] = srcPixels[rowOffset + x]
                    continue
                }
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (s in 0 until samples) {
                    val scale = 1f - span * (s.toFloat() / (samples - 1))
                    val sx = (cx + dx * scale).roundToInt().coerceIn(0, w - 1)
                    val sy = (cy + dy * scale).roundToInt().coerceIn(0, h - 1)
                    val p = srcPixels[sy * w + sx]
                    sumR += (p shr 16) and 0xFF
                    sumG += (p shr 8) and 0xFF
                    sumB += p and 0xFF
                }
                outPixels[rowOffset + x] =
                    (0xFF shl 24) or
                    ((sumR / samples) shl 16) or
                    ((sumG / samples) shl 8) or
                    (sumB / samples)
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** 将原图降采样至最长边 512px 执行分通道高斯模糊后再双线性放大回原尺寸，兼顾性能与内存。 */
    private fun gaussianBlurBitmap(source: Bitmap, strength: Float): Bitmap {
        val w = source.width
        val h = source.height
        val workScale = min(1f, 512f / max(w, h))
        val sw = (w * workScale).roundToInt().coerceAtLeast(1)
        val sh = (h * workScale).roundToInt().coerceAtLeast(1)
        val small = if (sw == w && sh == h) source else Bitmap.createScaledBitmap(source, sw, sh, true)
        val pixels = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        if (small !== source) small.recycle()

        val radius = (min(sw, sh) * 0.045f * strength).roundToInt().coerceAtLeast(1)
        val rChan = Gaussian.blur(FloatArray(pixels.size) { ((pixels[it] shr 16) and 0xFF).toFloat() }, sw, sh, radius)
        val gChan = Gaussian.blur(FloatArray(pixels.size) { ((pixels[it] shr 8) and 0xFF).toFloat() }, sw, sh, radius)
        val bChan = Gaussian.blur(FloatArray(pixels.size) { (pixels[it] and 0xFF).toFloat() }, sw, sh, radius)

        for (i in pixels.indices) {
            val r = rChan[i].roundToInt().coerceIn(0, 255)
            val g = gChan[i].roundToInt().coerceIn(0, 255)
            val b = bChan[i].roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val blurredSmall = Bitmap.createBitmap(pixels, sw, sh, Bitmap.Config.ARGB_8888)
        if (sw == w && sh == h) return blurredSmall
        val up = Bitmap.createScaledBitmap(blurredSmall, w, h, true)
        blurredSmall.recycle()
        return up
    }

    /** 三次 Hermite 平滑阶跃插值。 */
    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** 按权重 [t] 在两个不透明 RGB 颜色间进行线性插值。 */
    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val m = t.coerceIn(0f, 1f)
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * m).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * m).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * m).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }
}
