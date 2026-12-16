package com.luma.core.image.workflow

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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

/** 人脸区域定位器，供 AI 相机工作流近距离提取用户面部特征。 */
fun interface FaceLocator {
    /** 返回照片像素坐标系下包含额头与发际线留白的正方形人脸框；未检测到人脸时返回 null。 */
    fun faceBounds(photo: Bitmap): Rect?
}

/** 从 MediaPipe selfie_multiclass 模型提取的背景与面部皮肤逐像素置信度（与原图同分辨率）。 */
internal class SelfieConfidences(val background: FloatArray, val faceSkin: FloatArray)

/** 人像多类别分割推理接口。 */
internal fun interface SelfieInference {
    fun infer(photo: Bitmap): SelfieConfidences
}

/** 基于 MediaPipe selfie_multiclass 的端侧主体分割器：一次推理同时服务于人像抠图/贴纸和 AI 人脸裁剪。 */
class MediaPipeSubjectSegmenter internal constructor(
    private val inference: SelfieInference,
) : SubjectSegmenter, FaceLocator, AutoCloseable {
    private val inferenceLock = Any()

    constructor(context: Context, modelAssetPath: String) :
        this(MediaPipeSelfieInference(context.applicationContext, modelAssetPath))

    override fun matte(photo: Bitmap): Bitmap {
        val longest = max(photo.width, photo.height)
        val input = if (longest <= MAX_MATTE_SIDE) photo else {
            val scale = MAX_MATTE_SIDE.toFloat() / longest
            Bitmap.createScaledBitmap(photo, (photo.width * scale).roundToInt().coerceAtLeast(1),
                (photo.height * scale).roundToInt().coerceAtLeast(1), true)
        }
        try {
            val matte = PortraitCutout.confidenceMaskToMatte(input, selfieMulticlassPersonConfidence(infer(input).background))
            if (input === photo) return matte
            // Keep original RGB detail for callers that use the matte itself as a cutout.
            return try {
                Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).also { output ->
                    val canvas = Canvas(output)
                    canvas.drawBitmap(photo, null, Rect(0, 0, output.width, output.height), null)
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    canvas.drawBitmap(matte, null, Rect(0, 0, output.width, output.height), paint)
                }
            } finally {
                matte.recycle()
            }
        } finally {
            if (input !== photo) input.recycle()
        }
    }

    override fun faceBounds(photo: Bitmap): Rect? = faceCropBounds(infer(photo).faceSkin, photo.width, photo.height)

    /** 加锁执行推理，确保底层 TFLite / MediaPipe ImageSegmenter 实例线程安全。 */
    private fun infer(photo: Bitmap): SelfieConfidences = synchronized(inferenceLock) { inference.infer(photo) }

    override fun close() {
        synchronized(inferenceLock) {
            (inference as? AutoCloseable)?.close()
        }
    }

    companion object {
        private const val MAX_MATTE_SIDE = 1024
        const val MODEL_ASSET_PATH = "selfie_multiclass_256x256.tflite"
    }
}

/** selfie_multiclass 模型输出类别索引顺序：0=背景，1=头发，2=身体皮肤，3=面部皮肤，4=衣物，5=其他。 */
private const val BACKGROUND_CLASS = 0
private const val FACE_SKIN_CLASS = 3

/** MediaPipe ImageSegmenter 的懒加载封装，负责执行端侧 TFLite 推理并提取浮点置信度掩码。 */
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
        // MediaPipe 要求输入位图为 ARGB_8888；若格式不符则拷贝一份并在 finally 中回收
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

    /** 将 MediaPipe 输出的 MPImage 置信度缓冲读取为与 [photo] 像素数一致的 FloatArray。 */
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

/** 将背景置信度取反（1 - background），得到包含头发、皮肤与衣物在内的完整人物前景置信度。 */
internal fun selfieMulticlassPersonConfidence(backgroundConfidence: FloatArray): FloatArray {
    ensure(backgroundConfidence.all { it.isFinite() && it in 0f..1f }, LumaError.UNKNOWN)
    return FloatArray(backgroundConfidence.size) { 1f - backgroundConfidence[it] }
}

private const val FACE_THRESHOLD = 0.5f
private const val MIN_FACE_FRACTION = 0.001f
private const val MIN_FACE_PIXELS = 64

/** 裁剪边长相对面部皮肤外接框的放大倍率：留出足够空间以包含发际线、耳朵和下巴。 */
private const val CROP_SCALE = 1.9f

/** 将裁剪中心按面部高度向上偏移的比例，确保额头与头发完整保留在画框内。 */
private const val CROP_LIFT = 0.12f

/** 根据面部皮肤置信度计算画面内的正方形人脸裁剪框；可见面部像素过少时返回 null。 */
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
