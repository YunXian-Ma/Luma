package com.luma.core.media

import com.squareup.gifencoder.Color
import com.squareup.gifencoder.ColorQuantizer
import com.squareup.gifencoder.Ditherer
import com.squareup.gifencoder.Image
import com.squareup.gifencoder.Multiset

/*
 * Square gifencoder's own median-cut quantizer and Floyd-Steinberg ditherer scan every pixel
 * against the whole palette with boxed colours, which takes about 14 s for one 480x640 frame on a
 * mid-range phone. These two plug into the same extension points but work on a 32768-bin histogram
 * and a nearest-colour lookup table, so a frame takes a fraction of a second. Colours are matched at
 * 5 bits per channel, which is a little coarser than exact but not visible in a GIF.
 */

private const val BINS = 1 shl 15

private fun component(c: Color, index: Int) = (c.getComponent(index) * 255.0 + 0.5).toInt().coerceIn(0, 255)

/** Median cut over the colour histogram: repeatedly splits the box with the widest colour range at its pixel-count median. */
internal class HistogramQuantizer : ColorQuantizer {
    override fun quantize(colors: Multiset<Color>, maxColorCount: Int): MutableSet<Color> {
        val count = IntArray(BINS)
        val sumR = IntArray(BINS)
        val sumG = IntArray(BINS)
        val sumB = IntArray(BINS)
        for (color in colors.distinctElements) {
            val n = colors.count(color)
            val r = component(color, 0)
            val g = component(color, 1)
            val b = component(color, 2)
            val bin = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            count[bin] += n
            sumR[bin] += r * n
            sumG[bin] += g * n
            sumB[bin] += b * n
        }
        val bins = (0 until BINS).filter { count[it] > 0 }.toIntArray()
        val starts = ArrayList<Int>().apply { add(0) }
        val ends = ArrayList<Int>().apply { add(bins.size) }

        fun channel(bin: Int, ch: Int) = when (ch) {
            0 -> bin shr 10
            1 -> (bin shr 5) and 31
            else -> bin and 31
        }

        while (starts.size < maxColorCount) {
            var best = -1
            var bestRange = 0
            var bestChannel = 0
            for (i in starts.indices) {
                if (ends[i] - starts[i] < 2) continue
                for (ch in 0..2) {
                    var lo = 31
                    var hi = 0
                    for (k in starts[i] until ends[i]) {
                        val v = channel(bins[k], ch)
                        if (v < lo) lo = v
                        if (v > hi) hi = v
                    }
                    if (hi - lo + 1 > bestRange) {
                        bestRange = hi - lo + 1
                        best = i
                        bestChannel = ch
                    }
                }
            }
            if (best < 0) break

            val from = starts[best]
            val to = ends[best]
            val keys = LongArray(to - from) { (channel(bins[from + it], bestChannel).toLong() shl 32) or bins[from + it].toLong() }
            keys.sort()
            for (k in keys.indices) bins[from + k] = (keys[k] and 0xFFFFFFFFL).toInt()
            var total = 0L
            for (k in from until to) total += count[bins[k]]
            var running = 0L
            var cut = from + 1
            for (k in from until to - 1) {
                running += count[bins[k]]
                cut = k + 1
                if (running * 2 >= total) break
            }
            ends[best] = cut
            starts.add(cut)
            ends.add(to)
        }

        val palette = LinkedHashSet<Color>()
        for (i in starts.indices) {
            var n = 0L
            var r = 0L
            var g = 0L
            var b = 0L
            for (k in starts[i] until ends[i]) {
                val bin = bins[k]
                n += count[bin]
                r += sumR[bin]
                g += sumG[bin]
                b += sumB[bin]
            }
            if (n > 0) palette += Color(r / n / 255.0, g / n / 255.0, b / n / 255.0)
        }
        return palette
    }
}

/** Floyd-Steinberg error diffusion against the palette, using a lookup table for the nearest colour. */
internal class LookupDitherer : Ditherer {
    override fun dither(image: Image, palette: MutableSet<Color>): Image {
        val colors = palette.toList()
        val pr = IntArray(colors.size) { component(colors[it], 0) }
        val pg = IntArray(colors.size) { component(colors[it], 1) }
        val pb = IntArray(colors.size) { component(colors[it], 2) }
        val nearest = ShortArray(BINS)
        for (bin in 0 until BINS) {
            val r = ((bin shr 10) shl 3) + 4
            val g = (((bin shr 5) and 31) shl 3) + 4
            val b = ((bin and 31) shl 3) + 4
            var bestIndex = 0
            var bestDistance = Int.MAX_VALUE
            for (i in colors.indices) {
                val dr = r - pr[i]
                val dg = g - pg[i]
                val db = b - pb[i]
                val d = dr * dr + dg * dg + db * db
                if (d < bestDistance) {
                    bestDistance = d
                    bestIndex = i
                }
            }
            nearest[bin] = bestIndex.toShort()
        }

        val width = image.width
        val height = image.height
        val out = Array(height) { arrayOfNulls<Color>(width) }
        var current = FloatArray((width + 2) * 3)
        var next = FloatArray((width + 2) * 3)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val source = image.getColor(x, y)
                val o = (x + 1) * 3
                val r = (source.getComponent(0) * 255.0 + current[o]).toInt().coerceIn(0, 255)
                val g = (source.getComponent(1) * 255.0 + current[o + 1]).toInt().coerceIn(0, 255)
                val b = (source.getComponent(2) * 255.0 + current[o + 2]).toInt().coerceIn(0, 255)
                val index = nearest[((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)].toInt()
                out[y][x] = colors[index]
                val er = (r - pr[index]).toFloat()
                val eg = (g - pg[index]).toFloat()
                val eb = (b - pb[index]).toFloat()
                current[o + 3] += er * 7f / 16f
                current[o + 4] += eg * 7f / 16f
                current[o + 5] += eb * 7f / 16f
                next[o - 3] += er * 3f / 16f
                next[o - 2] += eg * 3f / 16f
                next[o - 1] += eb * 3f / 16f
                next[o] += er * 5f / 16f
                next[o + 1] += eg * 5f / 16f
                next[o + 2] += eb * 5f / 16f
                next[o + 3] += er / 16f
                next[o + 4] += eg / 16f
                next[o + 5] += eb / 16f
            }
            val swap = current
            current = next
            next = swap
            next.fill(0f)
        }
        @Suppress("UNCHECKED_CAST")
        return Image.fromColors(out as Array<Array<Color>>)
    }
}
