package com.luma.core.image

import android.graphics.Bitmap

object BitmapSplitter {
    /** Turns relative weights into cumulative boundaries in [0, total]; empty weights mean equal parts. */
    fun boundaries(total: Int, parts: Int, weights: List<Float>): IntArray {
        val w = if (weights.size == parts && weights.all { it > 0f }) weights else List(parts) { 1f }
        val sum = w.sum()
        val out = IntArray(parts + 1)
        var acc = 0f
        for (i in 0 until parts) {
            acc += w[i]
            out[i + 1] = if (i == parts - 1) total else Math.round(total * acc / sum)
        }
        return out
    }

    /** Cuts [src] into rows x columns tiles in reading order. */
    fun split(src: Bitmap, rows: Int, columns: Int, rowWeights: List<Float> = emptyList(), columnWeights: List<Float> = emptyList()): List<Bitmap> {
        val ys = boundaries(src.height, rows, rowWeights)
        val xs = boundaries(src.width, columns, columnWeights)
        val tiles = ArrayList<Bitmap>(rows * columns)
        for (r in 0 until rows) for (c in 0 until columns) {
            val w = (xs[c + 1] - xs[c]).coerceAtLeast(1)
            val h = (ys[r + 1] - ys[r]).coerceAtLeast(1)
            tiles += Bitmap.createBitmap(src, xs[c], ys[r], w, h)
        }
        return tiles
    }
}
