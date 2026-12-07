package com.luma.core.image.edit

import android.graphics.Bitmap
import android.graphics.Color
import com.luma.core.model.edit.EditBlurMode
import com.luma.core.model.edit.EditFilterPreset
import com.luma.core.model.edit.PhotoEditParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoEditRendererTest {

    @Test
    fun cropRotateAndPerspectiveTransformGeometryWithoutMutatingSource() {
        val source = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val params = PhotoEditParams(
            rotationQuarterTurns = 1,
            cropLeft = 0.25f,
            cropTop = 0.25f,
            cropRight = 0.75f,
            cropBottom = 0.75f,
            perspectiveVertical = 0.4f,
        )

        val result = PhotoEditRenderer.render(source, params)

        // Rotated 90° -> 80x120, then cropped to center 50% -> 40x60.
        assertEquals(40, result.width)
        assertEquals(60, result.height)
        assertEquals(120, source.width)
        assertEquals(80, source.height)
        assertEquals(Color.BLUE, result.getPixel(20, 30))
        result.recycle()
        source.recycle()
    }

    @Test
    fun exposureContrastSaturationTemperatureAndTintModifyPixels() {
        val source = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(120, 120, 120))
        }
        val warmMagenta = PhotoEditParams(
            brightness = 0.15f,
            contrast = 1.2f,
            temperature = 0.5f,
            tint = 0.5f,
        )

        val result = PhotoEditRenderer.render(source, warmMagenta)
        val px = result.getPixel(16, 16)

        assertTrue(Color.red(px) > Color.green(px))
        assertTrue(Color.red(px) > Color.blue(px))
        result.recycle()
        source.recycle()
    }

    @Test
    fun threeDLutFiltersDifferentiatePresetsAndRespectIntensity() {
        val source = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(180, 110, 80))
        }

        val bw = PhotoEditRenderer.render(
            source,
            PhotoEditParams(filterPreset = EditFilterPreset.BW, filterIntensity = 1f),
        )
        val bwPx = bw.getPixel(12, 12)
        assertEquals(Color.red(bwPx), Color.green(bwPx))
        assertEquals(Color.green(bwPx), Color.blue(bwPx))

        val cinema = PhotoEditRenderer.render(
            source,
            PhotoEditParams(filterPreset = EditFilterPreset.CINEMA, filterIntensity = 1f),
        )
        assertNotEquals(source.getPixel(12, 12), cinema.getPixel(12, 12))

        val zeroIntensity = PhotoEditRenderer.render(
            source,
            PhotoEditParams(filterPreset = EditFilterPreset.CINEMA, filterIntensity = 0f),
        )
        assertEquals(source.getPixel(12, 12), zeroIntensity.getPixel(12, 12))

        bw.recycle()
        cinema.recycle()
        zeroIntensity.recycle()
        source.recycle()
    }

    @Test
    fun portraitBackgroundBlurKeepsSubjectSharpAndBlursBackground() {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val matte = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                // High-frequency checkerboard background; solid red subject in center.
                val bgColor = if ((x + y) % 2 == 0) Color.WHITE else Color.BLACK
                val inSubject = x in 20..44 && y in 20..44
                source.setPixel(x, y, if (inSubject) Color.RED else bgColor)
                matte.setPixel(x, y, if (inSubject) Color.WHITE else Color.TRANSPARENT)
            }
        }

        val result = PhotoEditRenderer.render(
            source,
            PhotoEditParams(blurMode = EditBlurMode.PORTRAIT_BG, blurStrength = 0.85f),
            portraitMatte = matte,
        )

        // Subject center stays pure red.
        assertEquals(Color.RED, result.getPixel(32, 32))
        // Background checkerboard gets blurred toward mid-gray instead of pure black/white.
        val corner = result.getPixel(4, 4)
        assertTrue(Color.red(corner) in 50..205)

        result.recycle()
        matte.recycle()
        source.recycle()
    }

    @Test
    fun localAndRadialBlurModesKeepFocusCenterClearAndBlurEdges() {
        val source = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                source.setPixel(x, y, if ((x + y) % 2 == 0) Color.WHITE else Color.BLACK)
            }
        }

        val local = PhotoEditRenderer.render(
            source,
            PhotoEditParams(
                blurMode = EditBlurMode.LOCAL,
                blurStrength = 0.9f,
                blurCenterX = 0.5f,
                blurCenterY = 0.5f,
                blurRadius = 0.25f,
            ),
        )
        // Center stays crisp; edge is blurred toward gray.
        assertEquals(source.getPixel(32, 32), local.getPixel(32, 32))
        assertTrue(Color.red(local.getPixel(2, 2)) in 50..205)

        val radial = PhotoEditRenderer.render(
            source,
            PhotoEditParams(
                blurMode = EditBlurMode.RADIAL,
                blurStrength = 0.9f,
                blurCenterX = 0.5f,
                blurCenterY = 0.5f,
            ),
        )
        assertEquals(source.getPixel(32, 32), radial.getPixel(32, 32))
        assertTrue(Color.red(radial.getPixel(4, 9)) in 40..215)

        local.recycle()
        radial.recycle()
        source.recycle()
    }
}
