package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.workflow.SpriteSheet
import kotlin.math.roundToInt

/** Frames trim this share of each cell on every side so the white gutters never flash in the GIF. */
private const val GUTTER_INSET = 0.025f

/** Longest side of a GIF frame; GIF palettes make bigger frames heavy without looking better. */
private const val GIF_FRAME_MAX_SIDE = 480

/** Cuts a generated rows×columns animation sheet into equally sized frames, left to right, top to bottom. */
internal fun sliceSpriteSheet(sheet: Bitmap, layout: SpriteSheet): List<Bitmap> {
    val cellWidth = sheet.width / layout.columns
    val cellHeight = sheet.height / layout.rows
    val insetX = (cellWidth * GUTTER_INSET).roundToInt()
    val insetY = (cellHeight * GUTTER_INSET).roundToInt()
    val frameWidth = cellWidth - insetX * 2
    val frameHeight = cellHeight - insetY * 2
    val scale = minOf(1f, GIF_FRAME_MAX_SIDE.toFloat() / maxOf(frameWidth, frameHeight))
    val outWidth = (frameWidth * scale).roundToInt().coerceAtLeast(1)
    val outHeight = (frameHeight * scale).roundToInt().coerceAtLeast(1)
    return buildList {
        for (row in 0 until layout.rows) {
            for (column in 0 until layout.columns) {
                val cell = Bitmap.createBitmap(sheet, column * cellWidth + insetX, row * cellHeight + insetY, frameWidth, frameHeight)
                val frame = if (scale < 1f) Bitmap.createScaledBitmap(cell, outWidth, outHeight, true) else cell
                if (frame !== cell) cell.recycle()
                add(frame)
            }
        }
    }
}
