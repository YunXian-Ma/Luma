package com.luma.core.image.workflow

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Places a person cutout over a background so it looks shot there rather than pasted on:
 *
 * 1. **Edge choke**: a smoothstep on the matte trims the faint halo of the original backdrop.
 * 2. **Edge decontamination**: semi-transparent edge pixels mostly carry the old background colour, so they
 *    take the person's own colour spread outwards by a Gaussian blur of the premultiplied cutout.
 * 3. **Colour match**: per-channel gains pull the person's average colour part way to the background's.
 * 4. **Light wrap**: the blurred background bleeds a little light over the person's inner edge.
 * 5. **Ground shadow**: a blurred, slightly lowered copy of the matte darkens the background behind them.
 *
 * Gaussian blurs (three box passes) run on a downscaled working copy; full-resolution pixels are read and
 * written one row at a time, so memory stays close to the size of the inputs.
 */
internal object NaturalComposite {
    private const val WORK_LONG_SIDE = 768
    private const val EDGE_RADIUS = 0.006f
    private const val WRAP_RADIUS = 0.035f
    private const val SHADOW_RADIUS = 0.03f
    private const val SHADOW_DROP = 0.015f
    private const val SHADOW_STRENGTH = 0.3f
    private const val WRAP_STRENGTH = 0.5f
    private const val COLOR_MATCH = 0.28f
    private const val CHOKE_LOW = 0.1f
    private const val CHOKE_HIGH = 0.92f

    fun composite(base: Bitmap, subject: Bitmap, opacity: Float): Bitmap {
        val w = base.width
        val h = base.height
        val scale = min(1f, WORK_LONG_SIDE.toFloat() / max(w, h))
        val sw = (w * scale).roundToInt().coerceAtLeast(1)
        val sh = (h * scale).roundToInt().coerceAtLeast(1)
        val short = min(sw, sh).toFloat()

        val smallBase = channels(Bitmap.createScaledBitmap(base, sw, sh, true), base)
        val smallSubject = channels(Bitmap.createScaledBitmap(subject, sw, sh, true), subject)
        val alpha = smallSubject[3]

        val edgeRadius = (short * EDGE_RADIUS).roundToInt().coerceAtLeast(1)
        val edgeAlpha = Gaussian.blur(alpha, sw, sh, edgeRadius)
        val spread = Array(3) { c ->
            Gaussian.blur(FloatArray(alpha.size) { i -> smallSubject[c][i] * alpha[i] }, sw, sh, edgeRadius)
        }
        val wrapRadius = (short * WRAP_RADIUS).roundToInt().coerceAtLeast(1)
        val wrapAlpha = Gaussian.blur(alpha, sw, sh, wrapRadius)
        val blurredBase = Array(3) { c -> Gaussian.blur(smallBase[c], sw, sh, wrapRadius) }
        val drop = (sh * SHADOW_DROP).roundToInt()
        val lowered = FloatArray(alpha.size) { i -> val y = i / sw - drop; if (y < 0) 0f else alpha[y * sw + i % sw] }
        val shadow = Gaussian.blur(lowered, sw, sh, (short * SHADOW_RADIUS).roundToInt().coerceAtLeast(1))

        val gains = colorGains(smallSubject, smallBase)
        val maps = arrayOf(edgeAlpha, spread[0], spread[1], spread[2], wrapAlpha, blurredBase[0], blurredBase[1], blurredBase[2], shadow)
        val sampler = RowSampler(maps, sw, sh, w, h)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val baseRow = IntArray(w)
        val subjectRow = IntArray(w)
        val outRow = IntArray(w)
        val op = opacity.coerceIn(0f, 1f)
        for (y in 0 until h) {
            base.getPixels(baseRow, 0, w, 0, y, w, 1)
            subject.getPixels(subjectRow, 0, w, 0, y, w, 1)
            val rows = sampler.row(y)
            for (x in 0 until w) {
                val sp = subjectRow[x]
                val rawA = (sp ushr 24) / 255f
                val a = smoothstep(CHOKE_LOW, CHOKE_HIGH, rawA) * op
                val bp = baseRow[x]
                var br = ((bp shr 16) and 0xFF) / 255f
                var bg = ((bp shr 8) and 0xFF) / 255f
                var bb = (bp and 0xFF) / 255f
                val shade = 1f - sampler.at(rows[8], x) * SHADOW_STRENGTH * (1f - a)
                br *= shade
                bg *= shade
                bb *= shade
                if (a <= 0.001f) {
                    outRow[x] = pack(br, bg, bb)
                    continue
                }
                var fr = ((sp shr 16) and 0xFF) / 255f
                var fg = ((sp shr 8) and 0xFF) / 255f
                var fb = (sp and 0xFF) / 255f
                // Edge pixels borrow the person's own colour spread outward instead of the old backdrop.
                val spreadA = sampler.at(rows[0], x)
                if (spreadA > 0.02f && rawA < 0.98f) {
                    val clean = 1f - rawA
                    fr += (sampler.at(rows[1], x) / spreadA - fr) * clean
                    fg += (sampler.at(rows[2], x) / spreadA - fg) * clean
                    fb += (sampler.at(rows[3], x) / spreadA - fb) * clean
                }
                fr *= gains[0]
                fg *= gains[1]
                fb *= gains[2]
                val wrap = ((1f - sampler.at(rows[4], x)) * 2f).coerceIn(0f, 1f) * WRAP_STRENGTH
                fr += (sampler.at(rows[5], x) - fr) * wrap
                fg += (sampler.at(rows[6], x) - fg) * wrap
                fb += (sampler.at(rows[7], x) - fb) * wrap
                outRow[x] = pack(br + (fr - br) * a, bg + (fg - bg) * a, bb + (fb - bb) * a)
            }
            out.setPixels(outRow, 0, w, 0, y, w, 1)
        }
        return out
    }

    /** Per-channel gains moving the person's mean colour [COLOR_MATCH] of the way to the background's. */
    private fun colorGains(subject: Array<FloatArray>, base: Array<FloatArray>): FloatArray {
        val alpha = subject[3]
        val subjectSum = DoubleArray(3)
        val baseSum = DoubleArray(3)
        var weight = 0.0
        for (i in alpha.indices) {
            for (c in 0 until 3) baseSum[c] += base[c][i]
            if (alpha[i] > 0.8f) {
                weight += 1.0
                for (c in 0 until 3) subjectSum[c] += subject[c][i]
            }
        }
        if (weight < 16) return floatArrayOf(1f, 1f, 1f)
        return FloatArray(3) { c ->
            val subjectMean = (subjectSum[c] / weight).toFloat().coerceAtLeast(0.02f)
            val baseMean = (baseSum[c] / alpha.size).toFloat()
            (1f + (baseMean / subjectMean - 1f) * COLOR_MATCH).coerceIn(0.85f, 1.2f)
        }
    }

    /** R, G, B and A of [bitmap] as 0..1 floats; [bitmap] is recycled unless it is [source]. */
    private fun channels(bitmap: Bitmap, source: Bitmap): Array<FloatArray> {
        val n = bitmap.width * bitmap.height
        val pixels = IntArray(n)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        if (bitmap !== source) bitmap.recycle()
        return Array(4) { c ->
            val shift = when (c) { 0 -> 16; 1 -> 8; 2 -> 0; else -> 24 }
            FloatArray(n) { i -> ((pixels[i] ushr shift) and 0xFF) / 255f }
        }
    }

    private fun smoothstep(low: Float, high: Float, v: Float): Float {
        val t = ((v - low) / (high - low)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun pack(r: Float, g: Float, b: Float): Int =
        (0xFF shl 24) or
            ((r.coerceIn(0f, 1f) * 255f).roundToInt() shl 16) or
            ((g.coerceIn(0f, 1f) * 255f).roundToInt() shl 8) or
            (b.coerceIn(0f, 1f) * 255f).roundToInt()

    /** Bilinear upsampling of small maps, one full-resolution row at a time. */
    private class RowSampler(private val maps: Array<FloatArray>, private val sw: Int, private val sh: Int, w: Int, private val h: Int) {
        private val x0 = IntArray(w)
        private val x1 = IntArray(w)
        private val fx = FloatArray(w)
        private val rowBuffers = Array(maps.size) { FloatArray(sw) }

        init {
            val sx = sw.toFloat() / w
            for (x in 0 until w) {
                val p = ((x + 0.5f) * sx - 0.5f).coerceIn(0f, (sw - 1).toFloat())
                x0[x] = p.toInt()
                x1[x] = min(x0[x] + 1, sw - 1)
                fx[x] = p - x0[x]
            }
        }

        fun row(y: Int): Array<FloatArray> {
            val p = ((y + 0.5f) * sh / h - 0.5f).coerceIn(0f, (sh - 1).toFloat())
            val y0 = p.toInt()
            val y1 = min(y0 + 1, sh - 1)
            val fy = p - y0
            for (m in maps.indices) {
                val map = maps[m]
                val buffer = rowBuffers[m]
                val top = y0 * sw
                val bottom = y1 * sw
                for (i in 0 until sw) buffer[i] = map[top + i] + (map[bottom + i] - map[top + i]) * fy
            }
            return rowBuffers
        }

        fun at(row: FloatArray, x: Int): Float = row[x0[x]] + (row[x1[x]] - row[x0[x]]) * fx[x]
    }
}

/** Gaussian blur approximated by three separable box passes. */
internal object Gaussian {
    fun blur(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        if (radius < 1) return src.copyOf()
        var a = src.copyOf()
        var b = FloatArray(src.size)
        repeat(3) {
            boxHorizontal(a, b, w, h, radius)
            boxVertical(b, a, w, h, radius)
        }
        return a
    }

    private fun boxHorizontal(src: FloatArray, dst: FloatArray, w: Int, h: Int, r: Int) {
        val norm = 1f / (2 * r + 1)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (i in -r..r) sum += src[row + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                dst[row + x] = sum * norm
                sum += src[row + min(x + r + 1, w - 1)] - src[row + max(x - r, 0)]
            }
        }
    }

    private fun boxVertical(src: FloatArray, dst: FloatArray, w: Int, h: Int, r: Int) {
        val norm = 1f / (2 * r + 1)
        for (x in 0 until w) {
            var sum = 0f
            for (i in -r..r) sum += src[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                dst[y * w + x] = sum * norm
                sum += src[min(y + r + 1, h - 1) * w + x] - src[max(y - r, 0) * w + x]
            }
        }
    }
}
