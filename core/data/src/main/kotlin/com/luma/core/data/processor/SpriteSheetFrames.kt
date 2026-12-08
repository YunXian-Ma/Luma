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

/** Longest side of a GIF frame; GIF palettes make bigger frames heavy without looking better. */
private const val GIF_FRAME_MAX_SIDE = 480

/** Symmetric inset per cell side that drops thin gutter lines the model may draw between panels. */
private const val CELL_INSET_RATIO = 0.02f

/** Largest grid the generator is asked for on either axis. */
private const val MAX_GRID = 6

/** How far (fraction of the sheet side) a real gutter may sit from its arithmetic position. */
private const val GUTTER_SLACK_RATIO = 0.012f

/** A gutter line is near-uniform: this share of its pixels must be close to the line's median color. */
private const val GUTTER_UNIFORM_SHARE = 0.92f

/** Summed RGB distance from the median color that still counts as the same background. */
private const val GUTTER_COLOR_TOLERANCE = 40

/**
 * Cuts a rows×columns animation sheet into frames, left to right, top to bottom, by pure grid
 * arithmetic: cell = sheet size ÷ grid. Image models sometimes draw a different grid than asked
 * (e.g. 6×4 instead of 6×5), so the counts are first confirmed: a count is valid only when every
 * one of its arithmetic dividing lines lands on a plain background strip.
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
 * The largest count n (≥2) whose dividing lines k·side/n all sit on background, or null when the
 * sheet shows no gutters on this axis. Only the count is inferred; cut positions stay arithmetic.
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

/** Shrinks [cell] around its center to the outW:outH aspect; a no-op when the grid already matches. */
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

private fun renderFrame(sheet: Bitmap, src: Rect, outW: Int, outH: Int): Bitmap =
    Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { frame ->
        Canvas(frame).drawBitmap(sheet, src, Rect(0, 0, outW, outH), Paint(Paint.FILTER_BITMAP_FLAG))
    }
