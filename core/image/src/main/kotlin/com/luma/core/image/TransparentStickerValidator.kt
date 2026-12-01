package com.luma.core.image

import android.graphics.Bitmap

/** Returns whether [bitmap] contains at least one pixel that can reveal the layer underneath. */
object TransparentStickerValidator {
    fun hasTransparency(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.any { (it ushr 24) < 0xFF }
    }
}
