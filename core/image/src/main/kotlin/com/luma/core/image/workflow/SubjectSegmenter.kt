package com.luma.core.image.workflow

import android.graphics.Bitmap

/** Finds the person in a photo. Implementations throw `LumaException(NO_PERSON)` when there is nobody. */
fun interface SubjectSegmenter {
    /** A bitmap the size of [photo] whose alpha channel is the subject mask. */
    fun matte(photo: Bitmap): Bitmap
}
