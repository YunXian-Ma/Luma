package com.luma.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TransparentStickerValidatorTest {
    @Test
    fun acceptsBitmapWithTransparentPixels() {
        val bitmap = bitmapWithAlpha(alpha = 0)

        assertTrue(TransparentStickerValidator.hasTransparency(bitmap))
        bitmap.recycle()
    }

    @Test
    fun rejectsFullyOpaqueBitmap() {
        val bitmap = bitmapWithAlpha(alpha = 255)

        assertFalse(TransparentStickerValidator.hasTransparency(bitmap))
        bitmap.recycle()
    }

    @Test
    fun rejectsPngWhosePixelsAreAllOpaque() {
        val source = bitmapWithAlpha(alpha = 255)
        val encoded = ByteArrayOutputStream().use { output ->
            source.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        source.recycle()
        val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded.size)!!

        assertFalse(TransparentStickerValidator.hasTransparency(decoded))
        decoded.recycle()
    }

    private fun bitmapWithAlpha(alpha: Int): Bitmap =
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.argb(alpha, 200, 80, 20))
        }
}
