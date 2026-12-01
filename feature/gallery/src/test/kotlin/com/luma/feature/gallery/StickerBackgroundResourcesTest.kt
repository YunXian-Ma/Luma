package com.luma.feature.gallery

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StickerBackgroundResourcesTest {
    @Test
    fun bundledBackgroundsHaveOpaqueCoverageAcrossTheCanvas() {
        val context = RuntimeEnvironment.getApplication()
        val resources = listOf(
            R.drawable.sticker_background_beach,
            R.drawable.sticker_background_ocean,
            R.drawable.sticker_background_lake,
            R.drawable.sticker_background_mountain,
        )

        resources.forEach { resource ->
            val bitmap = context.getDrawable(resource)!!.toBitmap(320, 480, Bitmap.Config.ARGB_8888)
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) {
                    assertEquals(
                        "Background resource $resource has a transparent pixel at ($x, $y)",
                        255,
                        Color.alpha(bitmap.getPixel(x, y)),
                    )
                }
            }
            bitmap.recycle()
        }
    }
}
