package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.luma.core.workflow.SpriteSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SpriteSheetFramesTest {

    @Test
    fun slicesFiveByFourSheetAlongActualMarginsAndGuttersWithoutDistortingAspect() {
        val marginX = 24
        val marginY = 48
        val gutter = 10
        val panelW = 60
        val panelH = 80
        val cols = 4
        val rows = 5
        val sheetW = marginX * 2 + cols * panelW + (cols - 1) * gutter
        val sheetH = marginY * 2 + rows * panelH + (rows - 1) * gutter

        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val canvas = Canvas(sheet)
        val paint = Paint()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = marginX + c * (panelW + gutter)
                val top = marginY + r * (panelH + gutter)
                val idx = r * cols + c
                paint.color = Color.rgb(40 + idx * 9, 80, 200 - idx * 7)
                canvas.drawRect(left.toFloat(), top.toFloat(), (left + panelW).toFloat(), (top + panelH).toFloat(), paint)
            }
        }

        val frames = sliceSpriteSheet(sheet, SpriteSheet(rows = rows, columns = cols))

        assertEquals(20, frames.size)
        frames.forEachIndexed { idx, frame ->
            assertEquals(panelW, frame.width)
            assertEquals(panelH, frame.height)
            // No white gutter pixels leaked into corners or center.
            assertNotEquals(Color.WHITE, frame.getPixel(0, 0))
            assertNotEquals(Color.WHITE, frame.getPixel(frame.width - 1, frame.height - 1))
            val expectedColor = Color.rgb(40 + idx * 9, 80, 200 - idx * 7)
            assertEquals(expectedColor, frame.getPixel(frame.width / 2, frame.height / 2))
            frame.recycle()
        }
        sheet.recycle()
    }

    @Test
    fun explicitFrameSizeCenterCropsAndScalesEachCellToConfiguredDimensions() {
        val sheet = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val canvas = Canvas(sheet)
        val paint = Paint()
        val cellW = 90
        val cellH = 90
        val gutter = 10
        for (r in 0 until 5) {
            for (c in 0 until 4) {
                val left = c * (cellW + gutter)
                val top = r * (cellH + gutter)
                paint.color = Color.rgb(30 + r * 30, 120, 40 + c * 40)
                canvas.drawRect(left.toFloat(), top.toFloat(), (left + cellW).toFloat(), (top + cellH).toFloat(), paint)
            }
        }

        val frames = sliceSpriteSheet(
            sheet,
            SpriteSheet(rows = 5, columns = 4, frameMs = 120, frameWidth = 240, frameHeight = 300),
        )

        assertEquals(20, frames.size)
        frames.forEach { frame ->
            assertEquals(240, frame.width)
            assertEquals(300, frame.height)
            assertNotEquals(Color.WHITE, frame.getPixel(0, 0))
            assertNotEquals(Color.WHITE, frame.getPixel(239, 299))
            frame.recycle()
        }
        sheet.recycle()
    }
}
