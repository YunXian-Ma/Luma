package com.luma.core.image

import android.graphics.Bitmap
import kotlin.math.roundToInt
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.image.workflow.SubjectSegmenter

/** 基于本地主体置信度掩码生成透明背景的人像抠图。 */
object PortraitCutout {
    private const val EDGE_LOW = 0.35f
    private const val EDGE_HIGH = 0.75f
    private const val MIN_SUBJECT_RATIO = 0.01f
    private const val PADDING_RATIO = 0.04f

    /** 将浮点置信度掩码 [personConfidence] 线性拉伸映射为 Alpha 通道并合成 ARGB_8888 抠图位图。 */
    fun confidenceMaskToMatte(src: Bitmap, personConfidence: FloatArray): Bitmap {
        val w = src.width
        val h = src.height
        ensure(personConfidence.size == w * h, LumaError.UNKNOWN)
        ensure(personConfidence.all { it.isFinite() && it in 0f..1f }, LumaError.UNKNOWN)

        // 若原图非 ARGB_8888 格式，先拷贝一份可读写像素的 ARGB_8888 副本
        val input = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        try {
            val pixels = IntArray(w * h)
            input.getPixels(pixels, 0, w, 0, 0, w, h)

            var solid = 0
            for (i in pixels.indices) {
                // 在 [EDGE_LOW, EDGE_HIGH] 区间内做线性羽化，抑制边缘毛刺
                val alpha = ((personConfidence[i] - EDGE_LOW) / (EDGE_HIGH - EDGE_LOW))
                    .coerceIn(0f, 1f)
                    .times(255)
                    .roundToInt()
                pixels[i] = (alpha shl 24) or (pixels[i] and 0x00FFFFFF)
                if (alpha == 255) solid++
            }
            // 前景实心像素占比过低时视为未检测到人物
            ensure(solid >= w * h * MIN_SUBJECT_RATIO, LumaError.NO_PERSON)

            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        } finally {
            if (input !== src) input.recycle()
        }
    }

    /** 执行人像分割并按非透明像素的最小外接矩形（含适当留白）裁切返回 ARGB 透明背景位图。 */
    fun cut(src: Bitmap, segmenter: SubjectSegmenter): Bitmap {
        val full = segmenter.matte(src)
        val w = full.width
        val h = full.height
        val pixels = IntArray(w * h)
        full.getPixels(pixels, 0, w, 0, 0, w, h)

        // 扫描所有 Alpha > 0 的前景像素，计算最小外接矩形
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val alpha = (pixels[y * w + x] ushr 24) and 0xFF
                if (alpha > 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val pad = (maxOf(w, h) * PADDING_RATIO).roundToInt()
        val left = (minX - pad).coerceAtLeast(0)
        val top = (minY - pad).coerceAtLeast(0)
        val right = (maxX + pad).coerceAtMost(w - 1)
        val bottom = (maxY + pad).coerceAtMost(h - 1)
        val cropped = Bitmap.createBitmap(full, left, top, right - left + 1, bottom - top + 1)
        if (cropped !== full) full.recycle()
        return cropped
    }
}
