package com.luma.core.image.workflow

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.image.PortraitCutout
import java.nio.ByteOrder

internal fun interface PersonConfidenceInference {
    fun infer(photo: Bitmap): FloatArray
}

class MediaPipeSubjectSegmenter internal constructor(
    private val inference: PersonConfidenceInference,
) : SubjectSegmenter, AutoCloseable {
    private val inferenceLock = Any()

    constructor(context: Context, modelAssetPath: String) :
        this(MediaPipePersonConfidenceInference(context.applicationContext, modelAssetPath))

    override fun matte(photo: Bitmap): Bitmap {
        val personConfidence = synchronized(inferenceLock) { inference.infer(photo) }
        return PortraitCutout.confidenceMaskToMatte(photo, personConfidence)
    }

    override fun close() {
        synchronized(inferenceLock) {
            (inference as? AutoCloseable)?.close()
        }
    }

    companion object {
        const val MODEL_ASSET_PATH = "selfie_multiclass_256x256.tflite"
    }
}

private class MediaPipePersonConfidenceInference(
    context: Context,
    modelAssetPath: String,
) : PersonConfidenceInference, AutoCloseable {
    private val segmenterDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ImageSegmenter.createFromOptions(
            context,
            ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(modelAssetPath).build())
                .setRunningMode(RunningMode.IMAGE)
                .setOutputCategoryMask(false)
                .setOutputConfidenceMasks(true)
                .build(),
        )
    }
    private val segmenter: ImageSegmenter
        get() = segmenterDelegate.value

    override fun infer(photo: Bitmap): FloatArray {
        val input = if (photo.config == Bitmap.Config.ARGB_8888) {
            photo
        } else {
            photo.copy(Bitmap.Config.ARGB_8888, false)
        }
        try {
            val result = segmenter.segment(BitmapImageBuilder(input).build())
            val masks = result.confidenceMasks().orElse(null)
            if (masks.isNullOrEmpty()) {
                com.luma.core.common.fail(LumaError.UNKNOWN)
            }

            val backgroundMask = masks.first()
            ensure(
                backgroundMask.width == photo.width && backgroundMask.height == photo.height,
                LumaError.UNKNOWN,
            )
            val backgroundBuffer = ByteBufferExtractor.extract(backgroundMask)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            ensure(backgroundBuffer.capacity() == photo.width * photo.height, LumaError.UNKNOWN)

            val backgroundConfidence = FloatArray(backgroundBuffer.capacity()) {
                backgroundBuffer.get(it)
            }
            return selfieMulticlassPersonConfidence(backgroundConfidence)
        } finally {
            if (input !== photo) input.recycle()
        }
    }

    override fun close() {
        if (segmenterDelegate.isInitialized()) segmenter.close()
    }
}

internal fun selfieMulticlassPersonConfidence(backgroundConfidence: FloatArray): FloatArray {
    ensure(backgroundConfidence.all { it.isFinite() && it in 0f..1f }, LumaError.UNKNOWN)
    return FloatArray(backgroundConfidence.size) { 1f - backgroundConfidence[it] }
}
