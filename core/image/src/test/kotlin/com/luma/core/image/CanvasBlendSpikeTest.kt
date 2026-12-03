package com.luma.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CanvasBlendSpikeTest {
    @Test
    fun screenBlendOfQuarterGrayOverHalfGrayIsAboutTwoFifthsBrighter() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF808080.toInt())
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            color = 0xFF404040.toInt()
        }
        canvas.drawRect(0f, 0f, 8f, 8f, paint)

        val centerPixel = bitmap.getPixel(4, 4)

        assertEquals(160.0, Color.red(centerPixel).toDouble(), 2.0)
    }
}
