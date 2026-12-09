package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.luma.core.workflow.SpriteSheet
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** GIF 单帧最长边上限；受限于 GIF 256 色调色板，过大分辨率只会增加体积而无明显画质提升。 */
private const val GIF_FRAME_MAX_SIDE = 480

/** 每个单元格四边的对称内缩比例，用于裁掉模型在宫格之间绘制的细分隔线。 */
private const val CELL_INSET_RATIO = 0.02f

/** 图像生成模型在单轴上支持探测的最大网格数。 */
private const val MAX_GRID = 6

/** 实际分隔线相对理论等分位置允许的偏移比例。 */
private const val GUTTER_SLACK_RATIO = 0.012f

/** 判定一条线属于纯色背景分隔线的最低像素一致比例。 */
private const val GUTTER_UNIFORM_SHARE = 0.92f

/** 判定像素与中位背景色一致的最大 RGB 曼哈顿距离。 */
private const val GUTTER_COLOR_TOLERANCE = 40

/**
 * 将 rows×columns 的雪碧图按“从左到右、从上到下”切分为单帧列表（采用纯网格等分：单元格 = 整图尺寸 ÷ 网格数）。
 * 由于图像模型实际绘制的行列数有时会偏离请求（例如请求 6×5 却画出 6×4），因此先校验实际绘制的网格数：
 * 只有当某网格数对应的全部等分分隔线都落在纯色背景带上时，该网格数才被采纳。
 */
internal fun sliceSpriteSheet(sheet: Bitmap, layout: SpriteSheet): List<Bitmap> {
    val pixels = IntArray(sheet.width * sheet.height)
    sheet.getPixels(pixels, 0, sheet.width, 0, 0, sheet.width, sheet.height)
    val columns = drawnGridCount(pixels, sheet.width, sheet.height, vertical = true) ?: layout.columns
    val rows = drawnGridCount(pixels, sheet.width, sheet.height, vertical = false) ?: layout.rows

    val cellW = sheet.width.toFloat() / columns
    val cellH = sheet.height.toFloat() / rows
    val insetX = cellW * CELL_INSET_RATIO
    val insetY = cellH * CELL_INSET_RATIO

    val explicitW = layout.frameWidth?.takeIf { it > 0 }
    val explicitH = layout.frameHeight?.takeIf { it > 0 }
    val targetW = if (explicitW != null && explicitH != null) explicitW.toFloat() else cellW - 2 * insetX
    val targetH = if (explicitW != null && explicitH != null) explicitH.toFloat() else cellH - 2 * insetY
    val scale = min(1f, GIF_FRAME_MAX_SIDE / max(targetW, targetH))
    val outW = (targetW * scale).roundToInt().coerceAtLeast(1)
    val outH = (targetH * scale).roundToInt().coerceAtLeast(1)

    return buildList {
        for (row in 0 until rows) {
            for (col in 0 until columns) {
                val cell = Rect(
                    (col * cellW + insetX).roundToInt(),
                    (row * cellH + insetY).roundToInt(),
                    ((col + 1) * cellW - insetX).roundToInt().coerceAtMost(sheet.width),
                    ((row + 1) * cellH - insetY).roundToInt().coerceAtMost(sheet.height),
                )
                add(renderFrame(sheet, centerCropToAspect(cell, outW, outH), outW, outH))
            }
        }
    }
}

/**
 * 探测在指定方向上满足“所有等分线 k·side/n 均位于纯色背景分隔带”的最大网格数 n（≥2）；
 * 若整图未检测到分隔带则返回 null。此函数仅用于推断真实网格数，实际裁切坐标仍按等分计算。
 */
private fun drawnGridCount(pixels: IntArray, w: Int, h: Int, vertical: Boolean): Int? {
    val side = if (vertical) w else h
    val slack = max(1, (side * GUTTER_SLACK_RATIO).roundToInt())
    return (MAX_GRID downTo 2).firstOrNull { n ->
        (1 until n).all { k ->
            val center = (k * side.toFloat() / n).roundToInt()
            (max(0, center - slack)..min(side - 1, center + slack)).any { line ->
                isUniformLine(pixels, w, h, line, vertical)
            }
        }
    }
}

/** 隔点采样整条扫描线，判断其像素颜色是否足够接近中位背景色。 */
private fun isUniformLine(pixels: IntArray, w: Int, h: Int, line: Int, vertical: Boolean): Boolean {
    val length = if (vertical) h else w
    val samples = IntArray((length + 1) / 2) { i ->
        if (vertical) pixels[i * 2 * w + line] else pixels[line * w + i * 2]
    }
    val medR = medianChannel(samples, 16)
    val medG = medianChannel(samples, 8)
    val medB = medianChannel(samples, 0)
    val matching = samples.count { c ->
        abs(((c shr 16) and 0xFF) - medR) + abs(((c shr 8) and 0xFF) - medG) + abs((c and 0xFF) - medB) <=
            GUTTER_COLOR_TOLERANCE
    }
    return matching >= samples.size * GUTTER_UNIFORM_SHARE
}

/** 通过 256 桶直方图线性计算指定颜色通道（由 [shift] 位移指定）的中位数。 */
private fun medianChannel(samples: IntArray, shift: Int): Int {
    val histogram = IntArray(256)
    for (c in samples) histogram[(c shr shift) and 0xFF]++
    var seen = 0
    for (value in 0..255) {
        seen += histogram[value]
        if (seen * 2 >= samples.size) return value
    }
    return 255
}

/** 将 [cell] 围绕中心裁切为与 outW:outH 一致的宽高比；若比例已匹配则保持原矩形不变。 */
private fun centerCropToAspect(cell: Rect, outW: Int, outH: Int): Rect {
    val targetAspect = outW.toFloat() / outH
    val cellAspect = cell.width().toFloat() / cell.height()
    return if (cellAspect > targetAspect) {
        val w = (cell.height() * targetAspect).roundToInt().coerceAtLeast(1)
        val left = cell.left + (cell.width() - w) / 2
        Rect(left, cell.top, left + w, cell.bottom)
    } else {
        val h = (cell.width() / targetAspect).roundToInt().coerceAtLeast(1)
        val top = cell.top + (cell.height() - h) / 2
        Rect(cell.left, top, cell.right, top + h)
    }
}

/** 将雪碧图中的 [src] 区域双线性缩放绘制到 [outW]×[outH] 的独立 ARGB_8888 位图上。 */
private fun renderFrame(sheet: Bitmap, src: Rect, outW: Int, outH: Int): Bitmap =
    Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { frame ->
        Canvas(frame).drawBitmap(sheet, src, Rect(0, 0, outW, outH), Paint(Paint.FILTER_BITMAP_FLAG))
    }
