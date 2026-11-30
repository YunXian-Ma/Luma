package com.luma.core.designsystem

import kotlin.math.pow

data class GenieBox(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * macOS-style "genie" minimise as a bitmap mesh: rows near the target start collapsing first, so
 * the picture funnels into the target box. Row 0 is the edge closest to the target (the top).
 */
object GenieMath {
    const val COLS = 10
    const val ROWS = 24

    fun mesh(t: Float, from: GenieBox, to: GenieBox, cols: Int = COLS, rows: Int = ROWS): FloatArray {
        val out = FloatArray((cols + 1) * (rows + 1) * 2)
        var i = 0
        for (r in 0..rows) {
            val v = r / rows.toFloat()
            val tv = ((t - 0.38f * v) / 0.62f).coerceIn(0f, 1f)
            val pw = ease((tv * 1.35f).coerceIn(0f, 1f))
            val py = ease(tv)
            val cx = lerp(from.left + from.width / 2, to.left + to.width / 2, pw)
            val w = lerp(from.width, to.width, pw)
            val y = lerp(from.top + v * from.height, to.top + v * to.height, py)
            for (c in 0..cols) {
                val u = c / cols.toFloat()
                out[i++] = cx + (u - 0.5f) * w
                out[i++] = y
            }
        }
        return out
    }

    fun ease(t: Float): Float = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
}
