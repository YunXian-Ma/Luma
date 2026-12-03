package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LocalWorkflowImageEncoderTest {
    @Test
    fun encodesSubjectCutoutsAsPngAndPreservesSoftAlpha() = runBlocking {
        val encoder = LocalWorkflowImageEncoder { _: Long -> null }
        val cutout = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.TRANSPARENT)
            setPixel(1, 0, Color.argb(128, 255, 0, 0))
        }

        val dataUrl = encoder.dataUrlWithAlpha(cutout)

        assertTrue(dataUrl.startsWith("data:image/png;base64,"))
        val encoded = dataUrl.substringAfter(',')
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val restored = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(0, Color.alpha(restored.getPixel(0, 0)))
        assertEquals(128, Color.alpha(restored.getPixel(1, 0)))
        restored.recycle()
        cutout.recycle()
    }
}
