package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import com.luma.core.workflow.SpriteSheet
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Fallback inset when no explicit gutter band is detected between cells. */
private const val FALLBACK_GUTTER_INSET = 0.025f

/** Longest side of a GIF frame; GIF palettes make bigger frames heavy without looking better. */
private const val GIF_FRAME_MAX_SIDE = 480

/** Color distance threshold (per channel sum) to consider a pixel part of the uniform background/gutter. */
private const val BG_COLOR_TOLERANCE = 36

/** Fraction of pixels in a scanline that must match background color to count as a gutter/margin. */
private const val GUTTER_MATCH_RATIO = 0.88f

/**
 * Cuts a generated rows×columns animation sheet into frames, left to right, top to bottom.
 * Detects outer margins and internal gutter bands so cells are cropped along their actual edges
 * without drifting or distorting the panel aspect ratio.
 */
internal fun sliceSpriteSheet(sheet: Bitmap, layout: SpriteSheet): List<Bitmap> {
    val w = sheet.width
    val h = sheet.height
    val pixels = IntArray(w * h)
    sheet.getPixels(pixels, 0, w, 0, 0, w, h)

    val bgColor = detectBorderColor(pixels, w, h)
    val content = detectContentBounds(pixels, w, h, bgColor)

    val colRanges = findAxisCellRanges(
        start = content.left,
        end = content.right,
        count = layout.columns,
        isLineBackground = { x -> columnBgRatio(pixels, w, x, content.top, content.bottom, bgColor) >= GUTTER_MATCH_RATIO },
    )
    val rowRanges = findAxisCellRanges(
        start = content.top,
        end = content.bottom,
        count = layout.rows,
        isLineBackground = { y -> rowBgRatio(pixels, w, y, content.left, content.right, bgColor) >= GUTTER_MATCH_RATIO },
    )

    val cellRects = buildList {
        for (row in rowRanges) {
            for (col in colRanges) {
                add(trimCellMargins(pixels, w, col.first, row.first, col.last + 1, row.last + 1, bgColor))
            }
        }
    }

    val explicitW = layout.frameWidth
    val explicitH = layout.frameHeight
    val hasExplicitSize = explicitW != null && explicitH != null && explicitW > 0 && explicitH > 0
    val targetW = if (hasExplicitSize) explicitW!! else median(cellRects.map { it.width() }).coerceAtLeast(1)
    val targetH = if (hasExplicitSize) explicitH!! else median(cellRects.map { it.height() }).coerceAtLeast(1)
    val scale = min(1f, GIF_FRAME_MAX_SIDE.toFloat() / max(targetW, targetH))
    val outW = (targetW * scale).roundToInt().coerceAtLeast(1)
    val outH = (targetH * scale).roundToInt().coerceAtLeast(1)

    return cellRects.map { rect ->
        val rawCell = Bitmap.createBitmap(
            sheet,
            rect.left,
            rect.top,
            rect.width().coerceAtLeast(1),
            rect.height().coerceAtLeast(1),
        )
        if (rawCell.width == outW && rawCell.height == outH) {
            rawCell
        } else if (hasExplicitSize) {
            // Center-crop to the configured frame aspect ratio, then scale to exact outW x outH.
            val targetAspect = outW.toFloat() / outH
            val cellAspect = rawCell.width.toFloat() / rawCell.height
            val cropRect = if (cellAspect > targetAspect) {
                val cw = (rawCell.height * targetAspect).roundToInt().coerceIn(1, rawCell.width)
                val cx = (rawCell.width - cw) / 2
                Rect(cx, 0, cx + cw, rawCell.height)
            } else {
                val ch = (rawCell.width / targetAspect).roundToInt().coerceIn(1, rawCell.height)
                val cy = (rawCell.height - ch) / 2
                Rect(0, cy, rawCell.width, cy + ch)
            }
            val cropped = if (cropRect.width() == rawCell.width && cropRect.height() == rawCell.height) {
                rawCell
            } else {
                Bitmap.createBitmap(rawCell, cropRect.left, cropRect.top, cropRect.width(), cropRect.height()).also {
                    rawCell.recycle()
                }
            }
            if (cropped.width == outW && cropped.height == outH) {
                cropped
            } else {
                Bitmap.createScaledBitmap(cropped, outW, outH, true).also { scaled ->
                    if (scaled !== cropped) cropped.recycle()
                }
            }
        } else {
            val fitScale = min(outW.toFloat() / rawCell.width, outH.toFloat() / rawCell.height)
            val drawW = (rawCell.width * fitScale).roundToInt().coerceAtLeast(1)
            val drawH = (rawCell.height * fitScale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(rawCell, drawW, drawH, true)
            if (scaled !== rawCell) rawCell.recycle()
            if (drawW == outW && drawH == outH) {
                scaled
            } else {
                val frame = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                frame.eraseColor(bgColor)
                val dx = (outW - drawW) / 2f
                val dy = (outH - drawH) / 2f
                Canvas(frame).drawBitmap(scaled, dx, dy, null)
                scaled.recycle()
                frame
            }
        }
    }
}

private fun detectBorderColor(pixels: IntArray, w: Int, h: Int): Int {
    val samples = intArrayOf(
        pixels[0],
        pixels[w - 1],
        pixels[(h - 1) * w],
        pixels[h * w - 1],
        pixels[w / 2],
        pixels[(h - 1) * w + w / 2],
        pixels[(h / 2) * w],
        pixels[(h / 2) * w + w - 1],
    )
    var best = samples[0]
    var bestScore = -1
    for (candidate in samples) {
        val score = samples.count { colorClose(it, candidate) }
        if (score > bestScore) {
            bestScore = score
            best = candidate
        }
    }
    return best
}

private fun detectContentBounds(pixels: IntArray, w: Int, h: Int, bgColor: Int): Rect {
    var left = 0
    while (left < w - 1 && columnBgRatio(pixels, w, left, 0, h, bgColor) >= GUTTER_MATCH_RATIO) left++
    var right = w
    while (right > left + 1 && columnBgRatio(pixels, w, right - 1, 0, h, bgColor) >= GUTTER_MATCH_RATIO) right--
    var top = 0
    while (top < h - 1 && rowBgRatio(pixels, w, top, 0, w, bgColor) >= GUTTER_MATCH_RATIO) top++
    var bottom = h
    while (bottom > top + 1 && rowBgRatio(pixels, w, bottom - 1, 0, w, bgColor) >= GUTTER_MATCH_RATIO) bottom--

    val cw = right - left
    val ch = bottom - top
    if (cw < w * 0.45f || ch < h * 0.45f) {
        return Rect(0, 0, w, h)
    }
    return Rect(left, top, right, bottom)
}

private inline fun findAxisCellRanges(
    start: Int,
    end: Int,
    count: Int,
    isLineBackground: (Int) -> Boolean,
): List<IntRange> {
    if (count <= 1) return listOf(start until end)
    val span = end - start
    val approxCell = span.toFloat() / count
    val searchRadius = max(3, (approxCell * 0.16f).roundToInt())

    val dividerBands = ArrayList<IntRange>(count - 1)
    for (i in 1 until count) {
        val expected = start + (approxCell * i).roundToInt()
        val sStart = (expected - searchRadius).coerceIn(start + 1, end - 2)
        val sEnd = (expected + searchRadius).coerceIn(sStart, end - 2)

        var bestBand: IntRange? = null
        var curStart = -1
        for (pos in sStart..sEnd) {
            if (isLineBackground(pos)) {
                if (curStart == -1) curStart = pos
            } else if (curStart != -1) {
                val band = curStart until pos
                if (bestBand == null || band.count() > bestBand.count()) bestBand = band
                curStart = -1
            }
        }
        if (curStart != -1) {
            val band = curStart..sEnd
            if (bestBand == null || band.count() > bestBand.count()) bestBand = band
        }

        if (bestBand != null && bestBand.first <= bestBand.last) {
            dividerBands.add(bestBand)
        } else {
            val inset = max(1, (approxCell * FALLBACK_GUTTER_INSET).roundToInt())
            val l = (expected - inset).coerceIn(start + 1, end - 2)
            val r = (expected + inset).coerceIn(l, end - 2)
            dividerBands.add(l..r)
        }
    }

    return buildList(count) {
        for (i in 0 until count) {
            val cellStart = if (i == 0) start else (dividerBands[i - 1].last + 1).coerceAtMost(end - 1)
            val cellEnd = if (i == count - 1) end - 1 else (dividerBands[i].first - 1).coerceAtLeast(cellStart)
            add(cellStart..cellEnd)
        }
    }
}

private fun trimCellMargins(
    pixels: IntArray,
    stride: Int,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
    bgColor: Int,
): Rect {
    var l = left
    var r = right
    var t = top
    var b = bottom
    val origW = r - l
    val origH = b - t
    while (r - l > origW * 0.78f && columnBgRatio(pixels, stride, l, t, b, bgColor) >= GUTTER_MATCH_RATIO) l++
    while (r - l > origW * 0.78f && columnBgRatio(pixels, stride, r - 1, t, b, bgColor) >= GUTTER_MATCH_RATIO) r--
    while (b - t > origH * 0.78f && rowBgRatio(pixels, stride, t, l, r, bgColor) >= GUTTER_MATCH_RATIO) t++
    while (b - t > origH * 0.78f && rowBgRatio(pixels, stride, b - 1, l, r, bgColor) >= GUTTER_MATCH_RATIO) b--
    return Rect(l, t, r, b)
}

private fun columnBgRatio(
    pixels: IntArray,
    stride: Int,
    x: Int,
    yStart: Int,
    yEnd: Int,
    bgColor: Int,
): Float {
    val count = yEnd - yStart
    if (count <= 0) return 0f
    var matches = 0
    for (y in yStart until yEnd) {
        if (colorClose(pixels[y * stride + x], bgColor)) matches++
    }
    return matches.toFloat() / count
}

private fun rowBgRatio(
    pixels: IntArray,
    stride: Int,
    y: Int,
    xStart: Int,
    xEnd: Int,
    bgColor: Int,
): Float {
    val count = xEnd - xStart
    if (count <= 0) return 0f
    var matches = 0
    val rowOffset = y * stride
    for (x in xStart until xEnd) {
        if (colorClose(pixels[rowOffset + x], bgColor)) matches++
    }
    return matches.toFloat() / count
}

private fun colorClose(c1: Int, c2: Int): Boolean {
    val dr = abs(Color.red(c1) - Color.red(c2))
    val dg = abs(Color.green(c1) - Color.green(c2))
    val db = abs(Color.blue(c1) - Color.blue(c2))
    return dr + dg + db <= BG_COLOR_TOLERANCE
}

private fun median(values: List<Int>): Int {
    if (values.isEmpty()) return 0
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
}
