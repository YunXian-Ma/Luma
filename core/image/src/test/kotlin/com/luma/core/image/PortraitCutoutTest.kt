package com.luma.core.image

import android.graphics.Bitmap
import android.graphics.Color
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.image.workflow.SubjectSegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PortraitCutoutTest {
    @Test
    fun confidenceMaskProducesFullSizeSoftAlpha() {
        val source = Bitmap.createBitmap(3, 1, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.RED)
            setPixel(1, 0, Color.GREEN)
            setPixel(2, 0, Color.BLUE)
        }

        val matte = PortraitCutout.confidenceMaskToMatte(source, floatArrayOf(0f, 0.5f, 1f))

        assertEquals(3, matte.width)
        assertEquals(1, matte.height)
        assertEquals(0, Color.alpha(matte.getPixel(0, 0)))
        assertEquals(96, Color.alpha(matte.getPixel(1, 0)))
        assertEquals(255, Color.alpha(matte.getPixel(2, 0)))
        assertEquals(Color.GREEN, matte.getPixel(1, 0) or (0xFF shl 24))
    }

    @Test
    fun emptyPersonMaskThrowsNoPerson() {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)

        val error = org.junit.Assert.assertThrows(LumaException::class.java) {
            PortraitCutout.confidenceMaskToMatte(source, FloatArray(100))
        }

        assertEquals(LumaError.NO_PERSON, error.error)
    }

    @Test
    fun nonArgbInputPreservesDimensions() {
        val source = Bitmap.createBitmap(2, 3, Bitmap.Config.RGB_565)

        val matte = PortraitCutout.confidenceMaskToMatte(source, FloatArray(6) { 1f })

        assertEquals(2, matte.width)
        assertEquals(3, matte.height)
        assertEquals(Bitmap.Config.ARGB_8888, matte.config)
        assertTrue((0 until matte.height).all { y ->
            (0 until matte.width).all { x -> Color.alpha(matte.getPixel(x, y)) == 255 }
        })
    }

    @Test
    fun cutUsesProvidedSegmenter() {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.MAGENTA)
        }
        val segmenter = SubjectSegmenter { photo ->
            Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).apply {
                for (y in 2..7) {
                    for (x in 2..7) {
                        setPixel(x, y, photo.getPixel(x, y))
                    }
                }
            }
        }

        val cutout = PortraitCutout.cut(source, segmenter)

        assertEquals(6, cutout.width)
        assertEquals(6, cutout.height)
        assertEquals(Color.MAGENTA, cutout.getPixel(3, 3))
    }
}
