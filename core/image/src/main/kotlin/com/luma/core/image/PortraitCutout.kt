package com.luma.core.image

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.nio.ByteOrder
import kotlin.math.roundToInt
import com.luma.core.common.LumaError
import com.luma.core.common.ensure

/**
 * On-device portrait cutout using ML Kit's bundled selfie segmenter (no Google Play services
 * needed). Must be called off the main thread.
 */
object PortraitCutout {
    private const val EDGE_LOW = 0.35f
    private const val EDGE_HIGH = 0.75f
    private const val MIN_SUBJECT_RATIO = 0.01f
    private const val PADDING_RATIO = 0.04f

    /**
     * Returns an ARGB_8888 bitmap the size of [src] whose alpha channel is the subject mask (RGB
     * is copied from [src]). Throws `LumaException(NO_PERSON)` when nobody is detected.
     */
    fun matte(src: Bitmap): Bitmap {
        val input = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        val segmenter = Segmentation.getClient(
            SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build(),
        )
        val mask = try {
            Tasks.await(segmenter.process(InputImage.fromBitmap(input, 0)))
        } finally {
            segmenter.close()
        }

        val w = input.width
        val h = input.height
        ensure(mask.width == w && mask.height == h, LumaError.UNKNOWN)
        val buffer = mask.buffer.order(ByteOrder.nativeOrder()).asFloatBuffer()
        val pixels = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)

        var solid = 0
        for (i in pixels.indices) {
            // Remap confidence so the soft ML edge becomes a tighter, cleaner matte.
            val a = ((buffer.get(i) - EDGE_LOW) / (EDGE_HIGH - EDGE_LOW)).coerceIn(0f, 1f)
            val alpha = (a * 255).roundToInt()
            pixels[i] = (alpha shl 24) or (pixels[i] and 0x00FFFFFF)
            if (alpha == 255) solid++
        }
        ensure(solid >= w * h * MIN_SUBJECT_RATIO, LumaError.NO_PERSON)

        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        full.setPixels(pixels, 0, w, 0, 0, w, h)
        if (input !== src) input.recycle()
        return full
    }

    /** Returns an ARGB bitmap where the background is transparent, cropped around the person. */
    fun cut(src: Bitmap): Bitmap {
        val full = matte(src)
        val w = full.width
        val h = full.height
        val pixels = IntArray(w * h)
        full.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val alpha = (pixels[y * w + x] ushr 24) and 0xFF
                if (alpha > 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val pad = (maxOf(w, h) * PADDING_RATIO).roundToInt()
        val left = (minX - pad).coerceAtLeast(0)
        val top = (minY - pad).coerceAtLeast(0)
        val right = (maxX + pad).coerceAtMost(w - 1)
        val bottom = (maxY + pad).coerceAtMost(h - 1)
        val cropped = Bitmap.createBitmap(full, left, top, right - left + 1, bottom - top + 1)
        if (cropped !== full) full.recycle()
        return cropped
    }
}
