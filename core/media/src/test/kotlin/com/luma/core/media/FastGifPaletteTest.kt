package com.luma.core.media

import com.squareup.gifencoder.Color
import com.squareup.gifencoder.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class FastGifPaletteTest {
    /** Smooth two-axis gradient with a little sensor-style noise: thousands of distinct colours. */
    private fun noisyGradient(width: Int, height: Int): Image {
        val random = Random(7)
        val rgb = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val r = (x * 255 / width + random.nextInt(-6, 7)).coerceIn(0, 255)
            val g = (y * 255 / height + random.nextInt(-6, 7)).coerceIn(0, 255)
            val b = ((x + y) * 255 / (width + height) + random.nextInt(-6, 7)).coerceIn(0, 255)
            (r shl 16) or (g shl 8) or b
        }
        return Image.fromRgb(rgb, width)
    }

    private fun histogram(image: Image) = com.squareup.gifencoder.HashMultiset<Color>().also { set ->
        for (i in 0 until image.numPixels) set.add(image.getColor(i))
    }

    @Test
    fun paletteHasAtMostRequestedColoursAndDitheredPixelsUseOnlyIt() {
        val image = noisyGradient(120, 90)
        val palette = HistogramQuantizer().quantize(histogram(image), 256)
        assertTrue(palette.size in 2..256)
        val dithered = LookupDitherer().dither(image, palette)
        for (i in 0 until dithered.numPixels) assertTrue(dithered.getColor(i) in palette)
    }

    @Test
    fun ditheredImageStaysCloseToTheOriginal() {
        val image = noisyGradient(120, 90)
        val palette = HistogramQuantizer().quantize(histogram(image), 256)
        val dithered = LookupDitherer().dither(image, palette)
        var error = 0.0
        for (i in 0 until image.numPixels) {
            for (ch in 0..2) error += abs(image.getColor(i).getComponent(ch) - dithered.getColor(i).getComponent(ch)) * 255
        }
        // Error diffusion keeps the average difference per channel to a few levels out of 255.
        assertTrue("mean error per channel was ${error / (image.numPixels * 3)}", error / (image.numPixels * 3) < 6.0)
    }

    @Test
    fun imageWithFewColoursKeepsThemAll() {
        val rgb = IntArray(100) { if (it % 2 == 0) 0xFF0000 else 0x0000FF }
        val image = Image.fromRgb(rgb, 10)
        val palette = HistogramQuantizer().quantize(histogram(image), 256)
        assertEquals(2, palette.size)
        val dithered = LookupDitherer().dither(image, palette)
        for (i in 0 until 100) assertEquals(image.getColor(i).getRgbInt(), dithered.getColor(i).getRgbInt())
    }
}
