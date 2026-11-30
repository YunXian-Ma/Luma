package com.luma.core.image.workflow

import android.graphics.Bitmap
import com.luma.core.image.PortraitCutout

/** Production [SubjectSegmenter] backed by the existing ML Kit selfie segmenter. */
object MlKitSubjectSegmenter : SubjectSegmenter {
    override fun matte(photo: Bitmap): Bitmap = PortraitCutout.matte(photo)
}
