package com.luma.core.media

import android.graphics.Bitmap
import com.squareup.gifencoder.ImageOptions
import java.io.BufferedOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import com.squareup.gifencoder.GifEncoder as SquareGifEncoder

/**
 * Writes an animated GIF to [file] with Square's gifencoder: every frame gets its own 256-colour
 * median-cut palette and Floyd-Steinberg dithering, so gradients and skin tones stay smooth (see
 * FastGifPalette.kt for why the library's own quantizer and ditherer are replaced). All
 * frames are [width] x [height] or are scaled to it. Encoding is CPU-heavy; call it off the main thread.
 */
class GifEncoder(file: File, private val width: Int, private val height: Int, loop: Boolean) {
    private val out = BufferedOutputStream(file.outputStream())
    // A loop count of 0 repeats forever; a single-play GIF has to omit the looping extension, which the library can't do, so it plays twice.
    private val encoder = SquareGifEncoder(out, width, height, if (loop) 0 else 1)
    private val pixels = IntArray(width * height)
    private val quantizer = HistogramQuantizer()
    private val ditherer = LookupDitherer()

    fun addFrame(bitmap: Bitmap, delayMs: Int) {
        val sized = if (bitmap.width == width && bitmap.height == height) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true)
        sized.getPixels(pixels, 0, width, 0, 0, width, height)
        if (sized !== bitmap) sized.recycle()
        for (i in pixels.indices) pixels[i] = pixels[i] and 0xFFFFFF
        val options = ImageOptions()
            .setColorQuantizer(quantizer)
            .setDitherer(ditherer)
            .setDelay(delayMs.coerceAtLeast(MIN_DELAY_MS).toLong(), TimeUnit.MILLISECONDS)
        encoder.addImage(pixels, width, options)
    }

    fun finish() {
        try {
            encoder.finishEncoding()
        } finally {
            out.close()
        }
    }

    private companion object {
        const val MIN_DELAY_MS = 20
    }
}
