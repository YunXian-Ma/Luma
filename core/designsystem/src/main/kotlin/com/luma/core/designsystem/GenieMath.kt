package com.luma.core.designsystem

import kotlin.math.pow

/** 表示“神奇效果（Genie）”动画起点或终点的矩形区域（根坐标系像素值）。 */
data class GenieBox(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * 仿 macOS“神奇效果（Genie）”最小化变形网格计算器：
 * 靠近目标区域的行会更早开始收缩，使画面像漏斗般吸入目标框内。第 0 行是最靠近目标的边缘（顶部）。
 */
object GenieMath {
    const val COLS = 10
    const val ROWS = 24

    /**
     * 根据动画进度 [t]（0f..1f），计算从 [from] 变形到 [to] 的二维网格顶点坐标数组。
     */
    fun mesh(t: Float, from: GenieBox, to: GenieBox, cols: Int = COLS, rows: Int = ROWS): FloatArray {
        val out = FloatArray((cols + 1) * (rows + 1) * 2)
        var i = 0
        for (r in 0..rows) {
            val v = r / rows.toFloat()
            // 越靠后的行延迟启动变形，形成漏斗吸入曲线
            val tv = ((t - 0.38f * v) / 0.62f).coerceIn(0f, 1f)
            // 宽度比纵向位置更早收敛到目标宽度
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

    /** 三次方缓入缓出（easeInOutCubic）曲线。 */
    fun ease(t: Float): Float = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
}
