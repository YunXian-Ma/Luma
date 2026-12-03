package com.luma.core.image.workflow

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.image.PortraitCutout
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Locates the face so the image model can study the user's identity up close. */
fun interface FaceLocator {
    /** A square around the face with forehead/hair margin, in [photo] pixels; null when no face is visible. */
    fun faceBounds(photo: Bitmap): Rect?
}

/** Per-pixel confidences of the selfie_multiclass classes this app uses, at the photo's resolution. */
internal class SelfieConfidences(val background: FloatArray, val faceSkin: FloatArray)

internal fun interface SelfieInference {
    fun infer(photo: Bitmap): SelfieConfidences
}

/** One selfie_multiclass pass serves both the person matte (cutout/stickers) and the face crop (AI cameras). */
class MediaPipeSubjectSegmenter internal constructor(
    private val inference: SelfieInference,
) : SubjectSegmenter, FaceLocator, AutoCloseable {
    private val inferenceLock = Any()

    constructor(context: Context, modelAssetPath: String) :
        this(MediaPipeSelfieInference(context.applicationContext, modelAssetPath))

    override fun matte(photo: Bitmap): Bitmap =
        PortraitCutout.confidenceMaskToMatte(photo, selfieMulticlassPersonConfidence(infer(photo).background))

    override fun faceBounds(photo: Bitmap): Rect? = faceCropBounds(infer(photo).faceSkin, photo.width, photo.height)

    private fun infer(photo: Bitmap): SelfieConfidences = synchronized(inferenceLock) { inference.infer(photo) }

    override fun close() {
        synchronized(inferenceLock) {
            (inference as? AutoCloseable)?.close()
        }
    }

    companion object {
        const val MODEL_ASSET_PATH = "selfie_multiclass_256x256.tflite"
    }
}

/** selfie_multiclass category order: background, hair, body skin, face skin, clothes, others. */
private const val BACKGROUND_CLASS = 0
private const val FACE_SKIN_CLASS = 3

private class MediaPipeSelfieInference(
    context: Context,
    modelAssetPath: String,
) : SelfieInference, AutoCloseable {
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

    override fun infer(photo: Bitmap): SelfieConfidences {
        val input = if (photo.config == Bitmap.Config.ARGB_8888) photo else photo.copy(Bitmap.Config.ARGB_8888, false)
        try {
            val masks = segmenter.segment(BitmapImageBuilder(input).build()).confidenceMasks().orElse(null)
            if (masks.isNullOrEmpty() || masks.size <= FACE_SKIN_CLASS) fail(LumaError.UNKNOWN)
            return SelfieConfidences(
                background = masks[BACKGROUND_CLASS].toFloats(photo),
                faceSkin = masks[FACE_SKIN_CLASS].toFloats(photo),
            )
        } finally {
            if (input !== photo) input.recycle()
        }
    }

    private fun MPImage.toFloats(photo: Bitmap): FloatArray {
        ensure(width == photo.width && height == photo.height, LumaError.UNKNOWN)
        val buffer = ByteBufferExtractor.extract(this).order(ByteOrder.nativeOrder()).asFloatBuffer()
        ensure(buffer.capacity() == photo.width * photo.height, LumaError.UNKNOWN)
        return FloatArray(buffer.capacity()) { buffer.get(it) }
    }

    override fun close() {
        if (segmenterDelegate.isInitialized()) segmenter.close()
    }
}

internal fun selfieMulticlassPersonConfidence(backgroundConfidence: FloatArray): FloatArray {
    ensure(backgroundConfidence.all { it.isFinite() && it in 0f..1f }, LumaError.UNKNOWN)
    return FloatArray(backgroundConfidence.size) { 1f - backgroundConfidence[it] }
}

private const val FACE_THRESHOLD = 0.5f
private const val MIN_FACE_FRACTION = 0.001f
private const val MIN_FACE_PIXELS = 64

/** Crop side relative to the face-skin box: wide enough for hairline, ears and chin. */
private const val CROP_SCALE = 1.9f

/** Shifts the crop up by this fraction of the face height so the forehead and hair stay in frame. */
private const val CROP_LIFT = 0.12f

/** Square crop around the face-skin pixels, kept inside the photo; null when too little face is visible. */
internal fun faceCropBounds(faceConfidence: FloatArray, width: Int, height: Int): Rect? {
    ensure(faceConfidence.size == width * height, LumaError.UNKNOWN)
    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1
    var count = 0
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if (faceConfidence[row + x] > FACE_THRESHOLD) {
                count++
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    if (count < max(MIN_FACE_PIXELS, (width * height * MIN_FACE_FRACTION).roundToInt())) return null
    val faceWidth = maxX - minX + 1
    val faceHeight = maxY - minY + 1
    val side = min((max(faceWidth, faceHeight) * CROP_SCALE).roundToInt(), min(width, height))
    val centerX = (minX + maxX) / 2f
    val centerY = (minY + maxY) / 2f - faceHeight * CROP_LIFT
    val left = (centerX - side / 2f).roundToInt().coerceIn(0, width - side)
    val top = (centerY - side / 2f).roundToInt().coerceIn(0, height - side)
    return Rect(left, top, left + side, top + side)
}
