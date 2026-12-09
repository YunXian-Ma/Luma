package com.luma.core.image.edit

import android.graphics.Bitmap
import com.luma.core.model.edit.EditFilterPreset
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 紧凑型三维色彩查找表（3D LUT），采用三线性插值进行色彩映射。
 * 每个预设都会构建确定性的 [size]^3 RGB 色彩立方体，从而保证预览与导出成片色彩完全一致。
 */
class ColorLut3D(val size: Int, private val table: FloatArray) {
    init {
        require(size >= 2 && table.size == size * size * size * 3)
    }

    /** 对单个归一化 RGB 颜色执行三线性插值查表，返回映射后的 `[r, g, b]`。 */
    fun sample(r: Float, g: Float, b: Float): FloatArray {
        val maxIdx = size - 1
        val rx = r.coerceIn(0f, 1f) * maxIdx
        val gx = g.coerceIn(0f, 1f) * maxIdx
        val bx = b.coerceIn(0f, 1f) * maxIdx

        val r0 = floor(rx).toInt().coerceIn(0, maxIdx)
        val g0 = floor(gx).toInt().coerceIn(0, maxIdx)
        val b0 = floor(bx).toInt().coerceIn(0, maxIdx)
        val r1 = min(r0 + 1, maxIdx)
        val g1 = min(g0 + 1, maxIdx)
        val b1 = min(b0 + 1, maxIdx)

        val fr = rx - r0
        val fg = gx - g0
        val fb = bx - b0

        val out = FloatArray(3)
        for (c in 0 until 3) {
            val c000 = at(r0, g0, b0, c)
            val c100 = at(r1, g0, b0, c)
            val c010 = at(r0, g1, b0, c)
            val c110 = at(r1, g1, b0, c)
            val c001 = at(r0, g0, b1, c)
            val c101 = at(r1, g0, b1, c)
            val c011 = at(r0, g1, b1, c)
            val c111 = at(r1, g1, b1, c)

            // 依次沿 R、G、B 三个轴做线性插值
            val c00 = c000 + (c100 - c000) * fr
            val c10 = c010 + (c110 - c010) * fr
            val c01 = c001 + (c101 - c001) * fr
            val c11 = c011 + (c111 - c011) * fr

            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg

            out[c] = (c0 + (c1 - c0) * fb).coerceIn(0f, 1f)
        }
        return out
    }

    /** 读取网格顶点 `(r, g, b)` 第 [c] 通道的查找表值。 */
    private fun at(r: Int, g: Int, b: Int, c: Int): Float =
        table[((b * size + g) * size + r) * 3 + c]

    /** 逐行读取并原地将 3D LUT 调色结果按强度 [intensity] 混合到 [bitmap] 上。 */
    fun apply(bitmap: Bitmap, intensity: Float = 1f) {
        val mix = intensity.coerceIn(0f, 1f)
        if (mix <= 0.001f) return
        val w = bitmap.width
        val h = bitmap.height
        val row = IntArray(w)
        val maxIdx = size - 1
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = row[x]
                val a = p ushr 24
                val r = ((p shr 16) and 0xFF) / 255f
                val g = ((p shr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f

                val rx = r * maxIdx
                val gx = g * maxIdx
                val bx = b * maxIdx
                val r0 = rx.toInt().coerceIn(0, maxIdx)
                val g0 = gx.toInt().coerceIn(0, maxIdx)
                val b0 = bx.toInt().coerceIn(0, maxIdx)
                val r1 = min(r0 + 1, maxIdx)
                val g1 = min(g0 + 1, maxIdx)
                val b1 = min(b0 + 1, maxIdx)
                val fr = rx - r0
                val fg = gx - g0
                val fb = bx - b0

                val nr = trilinear(r0, g0, b0, r1, g1, b1, fr, fg, fb, 0)
                val ng = trilinear(r0, g0, b0, r1, g1, b1, fr, fg, fb, 1)
                val nb = trilinear(r0, g0, b0, r1, g1, b1, fr, fg, fb, 2)

                val outR = ((r + (nr - r) * mix).coerceIn(0f, 1f) * 255f).roundToInt()
                val outG = ((g + (ng - g) * mix).coerceIn(0f, 1f) * 255f).roundToInt()
                val outB = ((b + (nb - b) * mix).coerceIn(0f, 1f) * 255f).roundToInt()
                row[x] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
            bitmap.setPixels(row, 0, w, 0, y, w, 1)
        }
    }

    /** 对立方体单元的 8 个顶点在单通道 [c] 上执行三线性插值。 */
    private fun trilinear(
        r0: Int, g0: Int, b0: Int,
        r1: Int, g1: Int, b1: Int,
        fr: Float, fg: Float, fb: Float,
        c: Int,
    ): Float {
        val c000 = at(r0, g0, b0, c)
        val c100 = at(r1, g0, b0, c)
        val c010 = at(r0, g1, b0, c)
        val c110 = at(r1, g1, b0, c)
        val c001 = at(r0, g0, b1, c)
        val c101 = at(r1, g0, b1, c)
        val c011 = at(r0, g1, b1, c)
        val c111 = at(r1, g1, b1, c)

        val c00 = c000 + (c100 - c000) * fr
        val c10 = c010 + (c110 - c010) * fr
        val c01 = c001 + (c101 - c001) * fr
        val c11 = c011 + (c111 - c011) * fr
        val c0 = c00 + (c10 - c00) * fg
        val c1 = c01 + (c11 - c01) * fg
        return c0 + (c1 - c0) * fb
    }

    companion object {
        private const val LUT_SIZE = 9

        /** 根据滤镜预设枚举构建对应的 9×9×9 3D LUT；原图模式返回 null。 */
        fun forPreset(preset: EditFilterPreset): ColorLut3D? = when (preset) {
            EditFilterPreset.ORIGINAL -> null
            EditFilterPreset.FILM -> buildCube { r, g, b ->
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val sCurve = { v: Float -> (v * v * (3f - 2f * v)).coerceIn(0f, 1f) }
                val nr = 0.04f + 0.94f * sCurve(r * 1.03f) + (1f - luma) * 0.02f
                val ng = 0.03f + 0.93f * sCurve(g * 1.01f)
                val nb = 0.05f + 0.86f * sCurve(b * 0.94f) + (1f - luma) * 0.03f
                floatArrayOf(nr, ng, nb)
            }
            EditFilterPreset.BW -> buildCube { r, g, b ->
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val silver = ((luma - 0.5f) * 1.24f + 0.5f).coerceIn(0f, 1f)
                val lifted = 0.03f + silver * 0.95f
                floatArrayOf(lifted, lifted, lifted)
            }
            EditFilterPreset.VINTAGE -> buildCube { r, g, b ->
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val nr = 0.08f + (r * 0.88f + luma * 0.14f)
                val ng = 0.05f + (g * 0.82f + luma * 0.10f)
                val nb = 0.04f + (b * 0.66f + luma * 0.08f)
                floatArrayOf(nr, ng, nb)
            }
            EditFilterPreset.CINEMA -> buildCube { r, g, b ->
                // 经典电影感青橙（Teal & Orange）分离色调。
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val shadowWeight = (1f - luma).coerceIn(0f, 1f)
                val highWeight = luma.coerceIn(0f, 1f)
                val nr = (r * 1.04f - shadowWeight * 0.08f + highWeight * 0.11f)
                val ng = (g * 1.00f + shadowWeight * 0.05f + highWeight * 0.02f)
                val nb = (b * 0.96f + shadowWeight * 0.13f - highWeight * 0.10f)
                floatArrayOf(nr, ng, nb)
            }
            EditFilterPreset.LUT_FRESH -> buildCube { r, g, b ->
                // 通透日系清新色调：提亮高光，阴影偏清透青薄荷色。
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val lift = 0.04f * (1f - luma)
                val nr = (r * 0.96f + 0.04f + lift * 0.5f)
                val ng = (g * 1.02f + 0.03f + lift)
                val nb = (b * 1.06f + 0.04f + lift * 1.1f)
                floatArrayOf(nr, ng, nb)
            }
            EditFilterPreset.LUT_CYBER -> buildCube { r, g, b ->
                // 霓虹赛博分离色调：高光偏洋红，阴影偏深青蓝。
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val shadow = (1f - luma).coerceIn(0f, 1f)
                val high = luma.coerceIn(0f, 1f)
                val nr = r * 0.98f - shadow * 0.07f + high * 0.16f
                val ng = g * 0.92f + shadow * 0.07f - high * 0.06f
                val nb = b * 1.08f + shadow * 0.14f + high * 0.10f
                floatArrayOf(nr, ng, nb)
            }
        }

        /** 按 B → G → R 顺序采样色彩映射函数并生成扁平化 LUT 查找表。 */
        private inline fun buildCube(size: Int = LUT_SIZE, map: (Float, Float, Float) -> FloatArray): ColorLut3D {
            val table = FloatArray(size * size * size * 3)
            val denom = (size - 1).toFloat()
            var idx = 0
            for (bi in 0 until size) {
                val b = bi / denom
                for (gi in 0 until size) {
                    val g = gi / denom
                    for (ri in 0 until size) {
                        val r = ri / denom
                        val mapped = map(r, g, b)
                        table[idx++] = mapped[0].coerceIn(0f, 1f)
                        table[idx++] = mapped[1].coerceIn(0f, 1f)
                        table[idx++] = mapped[2].coerceIn(0f, 1f)
                    }
                }
            }
            return ColorLut3D(size, table)
        }
    }
}
