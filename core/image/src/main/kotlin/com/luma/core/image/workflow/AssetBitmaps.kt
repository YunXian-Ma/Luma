package com.luma.core.image.workflow

import android.graphics.Bitmap

/** Loads a generated asset for compositing. Implementations throw `LumaException(READ_FAILED)` when the file is missing or unreadable. */
fun interface AssetBitmaps {
    fun load(assetId: Long, maxSide: Int): Bitmap
}
