package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.luma.core.workflow.SpriteSheet
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SpriteSheetFramesTest {

    private val beige = Color.rgb(240, 232, 218)

    private fun cellColor(index: Int) = Color.rgb(30 + index * 7, 90, 220 - index * 6)

    /**
     * Mimics a model sheet: every cell shares the same plain background and the subject is split by a
     * background-colored band, which border-detection used to mistake for a grid divider.
     */
    private fun meme30Sheet(width: Int, height: Int, rows: Int, cols: Int): Bitmap {
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(beige) }
        val canvas = Canvas(sheet)
        val paint = Paint()
        val cellW = width.toFloat() / cols
        val cellH = height.toFloat() / rows
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = c * cellW
                val top = r * cellH
                paint.color = cellColor(r * cols + c)
                canvas.drawRect(left + cellW * 0.15f, top + cellH * 0.15f, left + cellW * 0.85f, top + cellH * 0.85f, paint)
                paint.color = beige
                canvas.drawRect(left + cellW * 0.25f, top, left + cellW * 0.32f, top + cellH, paint)
            }
        }
        return sheet
    }

    @Test
    fun splitsSheetByGridArithmeticEvenWhenCellsContainBackgroundBands() {
        val sheet = meme30Sheet(width = 1024, height = 1536, rows = 6, cols = 5)

        val frames = sliceSpriteSheet(
            sheet,
            SpriteSheet(rows = 6, columns = 5, frameWidth = 240, frameHeight = 300),
        )

        assertEquals(30, frames.size)
        frames.forEachIndexed { index, frame ->
            assertEquals(240, frame.width)
            assertEquals(300, frame.height)
            // Right of the band and in the subject: each frame must show its own cell only.
            assertEquals("frame $index", cellColor(index), frame.getPixel((frame.width * 0.6f).roundToInt(), frame.height / 2))
            assertEquals("frame $index", cellColor(index), frame.getPixel((frame.width * 0.2f).roundToInt(), frame.height / 2))
        }
    }

    @Test
    fun followsTheGridTheModelActuallyDrewWhenItDiffersFromTheConfig() {
        // Configured 6×5 but the model drew 6×4: cutting at fifths would slice through faces.
        val sheet = meme30Sheet(width = 1024, height = 1536, rows = 6, cols = 4)

        val frames = sliceSpriteSheet(
            sheet,
            SpriteSheet(rows = 6, columns = 5, frameWidth = 240, frameHeight = 300),
        )

        assertEquals(24, frames.size)
        frames.forEachIndexed { index, frame ->
            assertEquals(240, frame.width)
            assertEquals(300, frame.height)
            assertEquals("frame $index", cellColor(index), frame.getPixel((frame.width * 0.6f).roundToInt(), frame.height / 2))
        }
    }

    @Test
    fun keepsCellProportionsWhenNoFrameSizeIsConfigured() {
        // 300×200 cells (3:2).
        val sheet = meme30Sheet(width = 1200, height = 1000, rows = 5, cols = 4)

        val frames = sliceSpriteSheet(sheet, SpriteSheet(rows = 5, columns = 4))

        assertEquals(20, frames.size)
        frames.forEachIndexed { index, frame ->
            assertEquals(1.5f, frame.width.toFloat() / frame.height, 0.02f)
            assertEquals("frame $index", cellColor(index), frame.getPixel(frame.width * 3 / 5, frame.height / 2))
        }
    }
}
