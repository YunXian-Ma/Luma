package com.luma.core.media

import com.squareup.gifencoder.Color
import com.squareup.gifencoder.ColorQuantizer
import com.squareup.gifencoder.Ditherer
import com.squareup.gifencoder.Image
import com.squareup.gifencoder.Multiset

/*
 * Square gifencoder 自带的中位切分量化器与 Floyd-Steinberg 抖动器会对每个像素装箱遍历整个调色板，
 * 在中端手机上编码一帧 480x640 图像约需 14 秒。此处实现同一扩展接口，改用 32768 桶直方图（5-5-5 RGB）
 * 与最近色查找表，将单帧耗时降至零点几秒；每通道 5 bit 的量化粒度虽略粗糙，但在 GIF 中几乎不可察觉。
 */

private const val BINS = 1 shl 15

private fun component(c: Color, index: Int) = (c.getComponent(index) * 255.0 + 0.5).toInt().coerceIn(0, 255)

/** 基于色彩直方图的中位切分量化器：反复选取色彩跨度最大的桶区间，并在像素数中位数处一分为二。 */
internal class HistogramQuantizer : ColorQuantizer {
    override fun quantize(colors: Multiset<Color>, maxColorCount: Int): MutableSet<Color> {
        val count = IntArray(BINS)
        val sumR = IntArray(BINS)
        val sumG = IntArray(BINS)
        val sumB = IntArray(BINS)
        // 将所有颜色聚合到 32768 个 5-5-5 RGB 桶中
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
            // 按选定通道值对当前区间内的桶排序，并按像素累计总数在中位数位置切分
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

/** 基于查找表加速的 Floyd-Steinberg 误差扩散抖动器，避免逐像素线性扫描调色板。 */
internal class LookupDitherer : Ditherer {
    override fun dither(image: Image, palette: MutableSet<Color>): Image {
        val colors = palette.toList()
        val pr = IntArray(colors.size) { component(colors[it], 0) }
        val pg = IntArray(colors.size) { component(colors[it], 1) }
        val pb = IntArray(colors.size) { component(colors[it], 2) }
        // 预计算每个 5-5-5 颜色桶对应的最近调色板索引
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
        // 仅保留当前行与下一行的误差缓冲区，左右各留 1 像素哨兵避免边界判断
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
