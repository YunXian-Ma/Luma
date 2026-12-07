package com.luma.core.data.processor

import android.graphics.Bitmap
import android.util.Base64
import com.luma.core.common.LumaError
import com.luma.core.common.fail
import com.luma.core.creation.provider.ImageGenerationRequest
import com.luma.core.creation.provider.ImageModelClient
import com.luma.core.creation.prompt.Prompts
import com.luma.core.data.repository.AssetManager
import com.luma.core.image.BitmapLoader
import com.luma.core.image.PortraitCutout
import com.luma.core.image.workflow.FaceLocator
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.workflow.AIInputMode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface WorkflowImageInputEncoder {
    suspend fun dataUrl(bitmap: Bitmap): String

    suspend fun dataUrlWithAlpha(bitmap: Bitmap): String = dataUrl(bitmap)
}

/** A model-ready data URL plus the pixel size it was encoded at and, for templates, a tiny luminance grid. */
class EncodedImage(val dataUrl: String, val width: Int, val height: Int, val fingerprint: FloatArray? = null)

fun interface WorkflowAssetImageSource {
    suspend fun image(assetId: Long): EncodedImage
}

/** An installed AI scene prompt, addressed by a reference asset id or a prompt-only pack key. */
fun interface AIReferencePromptSource {
    fun promptFor(assetId: Long): String?

    /** Prompt-only AI cameras load their scene prompt by pack key instead of a reference-image asset ID. */
    fun promptForPack(cameraKey: String): String? = null
}

interface WorkflowImageRenderer {
    suspend fun render(source: Bitmap, workflow: CameraWorkflow): Bitmap
}

/**
 * AI camera renderer: the workflow data selects the user-image treatment, optional reference image input,
 * prompt source, and optional output grid.
 */
class RemoteWorkflowImageRenderer(
    private val imageClient: ImageModelClient,
    private val prompts: Prompts,
    private val imageEncoder: WorkflowImageInputEncoder,
    private val assetImages: WorkflowAssetImageSource,
    private val scenePrompts: AIReferencePromptSource,
    private val faceLocator: FaceLocator,
    private val subjectSegmenter: SubjectSegmenter,
) : WorkflowImageRenderer {
    override suspend fun render(source: Bitmap, workflow: CameraWorkflow): Bitmap {
        if (workflow.mode != CameraWorkflowMode.AI_CREATIVE) fail(LumaError.UNSUPPORTED_WORK)
        val templateId = workflow.referenceImageAssetId
        val promptPackKey = workflow.promptPackKey
        val sprite = workflow.sprite
        val scene = when {
            promptPackKey != null -> scenePrompts.promptForPack(promptPackKey)
                ?.takeIf(String::isNotBlank) ?: fail(LumaError.ASSET_FAILED)
            templateId != null -> scenePrompts.promptFor(templateId)
                ?.takeIf(String::isNotBlank) ?: workflow.generationPrompt.orEmpty()
            else -> workflow.generationPrompt.orEmpty()
        }
        val identity = identityImage(source, workflow.aiInputMode)
        val template = if (workflow.shouldIncludeReferenceImage) {
            assetImages.image(templateId ?: fail(LumaError.AI_RESPONSE_INVALID))
        } else {
            null
        }
        val (width, height) = when {
            template != null -> supportedModelSize(template.width, template.height)
            sprite != null -> {
                val fw = sprite.frameWidth
                val fh = sprite.frameHeight
                if (fw != null && fh != null) {
                    supportedModelSize(sprite.columns * fw, sprite.rows * fh)
                } else {
                    supportedModelSize(sprite.columns, sprite.rows)
                }
            }
            else -> supportedModelSize(source.width, source.height)
        }
        val prompt = when {
            template != null -> prompts.aiCameraPrompt(scene, sprite)
            sprite != null -> prompts.aiAnimationPrompt(scene, sprite)
            else -> prompts.aiIdentityPrompt(scene)
        }
        if (template == null) {
            return imageClient.generate(
                ImageGenerationRequest(
                    prompt = prompt,
                    width = width,
                    height = height,
                    referenceImageDataUrls = listOf(identity),
                    resizeToTarget = false,
                ),
            )
        }

        repeat(ECHO_RETRIES + 1) { attempt ->
            val result = imageClient.generate(
                ImageGenerationRequest(
                    prompt = if (attempt == 0) prompt else prompt + ECHO_REMINDER,
                    width = width,
                    height = height,
                    referenceImageDataUrls = listOf(identity, template.dataUrl),
                ),
            )
            // Models sometimes hand the template straight back instead of swapping anyone in.
            if (!isTemplateEcho(result, template.fingerprint)) return result
            result.recycle()
        }
        fail(LumaError.AI_RESPONSE_INVALID)
    }

    private suspend fun identityImage(source: Bitmap, mode: AIInputMode): String = when (mode) {
        AIInputMode.FULL_PHOTO -> imageEncoder.dataUrl(source)
        AIInputMode.PERSON_CUTOUT -> cutoutImage(source)
        AIInputMode.FACE_CROP -> {
            val bounds = faceLocator.faceBounds(source)
            if (bounds == null) {
                cutoutImage(source)
            } else {
                val face = Bitmap.createBitmap(source, bounds.left, bounds.top, bounds.width(), bounds.height())
                try {
                    imageEncoder.dataUrl(face)
                } finally {
                    if (face !== source) face.recycle()
                }
            }
        }
    }

    private suspend fun cutoutImage(source: Bitmap): String {
        val cutout = PortraitCutout.cut(source, subjectSegmenter)
        try {
            return imageEncoder.dataUrlWithAlpha(cutout)
        } finally {
            cutout.recycle()
        }
    }
}

/** A grid of average luminance (0..1), enough to tell "the same picture" from "a redrawn picture". */
internal fun luminanceFingerprint(bitmap: Bitmap): FloatArray {
    val small = Bitmap.createScaledBitmap(bitmap, FINGERPRINT_SIDE, FINGERPRINT_SIDE, true)
    try {
        val pixels = IntArray(FINGERPRINT_SIDE * FINGERPRINT_SIDE)
        small.getPixels(pixels, 0, FINGERPRINT_SIDE, 0, 0, FINGERPRINT_SIDE, FINGERPRINT_SIDE)
        return FloatArray(pixels.size) { i ->
            val p = pixels[i]
            (0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)) / 255f
        }
    } finally {
        if (small !== bitmap) small.recycle()
    }
}

/**
 * True when [result] is the template returned unchanged: every cell stays within re-encoding noise. A real
 * swap redraws at least the faces, so some cells always move well past [ECHO_MAX_CELL_DELTA].
 */
internal fun isTemplateEcho(result: Bitmap, templateFingerprint: FloatArray?): Boolean {
    if (templateFingerprint == null) return false
    val fingerprint = luminanceFingerprint(result)
    return fingerprint.indices.all { kotlin.math.abs(fingerprint[it] - templateFingerprint[it]) < ECHO_MAX_CELL_DELTA }
}

private fun supportedModelSize(width: Int, height: Int): Pair<Int, Int> {
    val aspect = width.toFloat() / height
    return when {
        aspect > 1.25f -> 1536 to 1024
        aspect < 0.9f -> 1024 to 1536
        else -> 1024 to 1024
    }
}

/** JPEG-encodes photos and templates, PNG-encodes transparent cutouts, for model input. */
class LocalWorkflowImageEncoder(
    private val assetFile: suspend (Long) -> File?,
) : WorkflowImageInputEncoder, WorkflowAssetImageSource {
    constructor(assets: AssetManager) : this(assets::file)

    override suspend fun dataUrl(bitmap: Bitmap): String = encodeWorkflowInputImage(bitmap, preserveAlpha = false)

    override suspend fun dataUrlWithAlpha(bitmap: Bitmap): String = encodeWorkflowInputImage(bitmap, preserveAlpha = true)

    override suspend fun image(assetId: Long): EncodedImage = withContext(Dispatchers.IO) {
        val file = assetFile(assetId) ?: fail(LumaError.READ_FAILED)
        if (!file.isFile) fail(LumaError.READ_FAILED)
        val bitmap = BitmapLoader.load(file, TEMPLATE_INPUT_MAX_SIDE)
        try {
            EncodedImage(
                encodeWorkflowInputImage(bitmap, preserveAlpha = false, maxSide = TEMPLATE_INPUT_MAX_SIDE),
                bitmap.width,
                bitmap.height,
                luminanceFingerprint(bitmap),
            )
        } finally {
            bitmap.recycle()
        }
    }
}

internal suspend fun encodeWorkflowInputImage(
    bitmap: Bitmap,
    preserveAlpha: Boolean,
    maxSide: Int = WORKFLOW_INPUT_MAX_SIDE,
): String = withContext(Dispatchers.IO) {
    val resized = resizeWorkflowInput(bitmap, maxSide)
    val format = if (preserveAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
    val mimeType = if (preserveAlpha) "image/png" else "image/jpeg"
    val quality = if (preserveAlpha) PNG_QUALITY else JPEG_QUALITY
    try {
        val encoded = ByteArrayOutputStream().use { out ->
            if (!resized.compress(format, quality, out)) fail(LumaError.READ_FAILED)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
        "data:$mimeType;base64,$encoded"
    } finally {
        if (resized !== bitmap) resized.recycle()
    }
}

private fun resizeWorkflowInput(bitmap: Bitmap, maxSide: Int): Bitmap {
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= maxSide) return bitmap
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    )
}

private const val WORKFLOW_INPUT_MAX_SIDE = 1024

/** Templates carry small text and fine detail the model must reproduce, so they travel larger. */
private const val TEMPLATE_INPUT_MAX_SIDE = 1536
private const val JPEG_QUALITY = 90
private const val FINGERPRINT_SIDE = 32
private const val ECHO_MAX_CELL_DELTA = 0.08f
private const val ECHO_RETRIES = 1
private const val ECHO_REMINDER =
    "\n\n注意：上一次的输出与参考图 2 一模一样，没有替换任何人。这一次必须重新绘制，把模板里每一个目标角色的脸都换成参考图 1 的人。"
private const val PNG_QUALITY = 100
