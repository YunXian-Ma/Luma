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
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface WorkflowImageInputEncoder {
    suspend fun dataUrl(bitmap: Bitmap): String

    suspend fun dataUrlWithAlpha(bitmap: Bitmap): String = dataUrl(bitmap)
}

/** A model-ready data URL plus the pixel size it was encoded at. */
class EncodedImage(val dataUrl: String, val width: Int, val height: Int)

fun interface WorkflowAssetImageSource {
    suspend fun image(assetId: Long): EncodedImage
}

/** The installed scene prompt of an AI camera's resource pack, keyed by its template asset id. */
fun interface AIReferencePromptSource {
    fun promptFor(assetId: Long): String?
}

interface WorkflowImageRenderer {
    suspend fun render(source: Bitmap, workflow: CameraWorkflow): Bitmap
}

/**
 * AI camera renderer: sends the user's face (identity, image 1) and the camera's template (image 2) to the
 * image model with the shared template-swap prompt, and returns a still in the template's aspect ratio.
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
        val templateId = workflow.referenceImageAssetId ?: fail(LumaError.AI_RESPONSE_INVALID)
        val scene = scenePrompts.promptFor(templateId)?.takeIf(String::isNotBlank) ?: fail(LumaError.AI_RESPONSE_INVALID)
        val identity = identityImage(source)
        val template = assetImages.image(templateId)
        val (width, height) = fitLongSide(template.width, template.height, OUTPUT_LONG_SIDE)
        return imageClient.generate(
            ImageGenerationRequest(
                prompt = prompts.aiCameraPrompt(scene),
                width = width,
                height = height,
                referenceImageDataUrls = listOf(identity, template.dataUrl),
            ),
        )
    }

    /** A tight face crop carries far more identity than a full-body cutout; the cutout is only the fallback. */
    private suspend fun identityImage(source: Bitmap): String {
        val bounds = faceLocator.faceBounds(source)
        if (bounds != null) {
            val face = Bitmap.createBitmap(source, bounds.left, bounds.top, bounds.width(), bounds.height())
            try {
                return imageEncoder.dataUrl(face)
            } finally {
                if (face !== source) face.recycle()
            }
        }
        val cutout = PortraitCutout.cut(source, subjectSegmenter)
        try {
            return imageEncoder.dataUrlWithAlpha(cutout)
        } finally {
            cutout.recycle()
        }
    }
}

internal fun fitLongSide(width: Int, height: Int, longSide: Int): Pair<Int, Int> {
    val scale = longSide.toFloat() / maxOf(width, height)
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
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
            EncodedImage(encodeWorkflowInputImage(bitmap, preserveAlpha = false, maxSide = TEMPLATE_INPUT_MAX_SIDE), bitmap.width, bitmap.height)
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
private const val OUTPUT_LONG_SIDE = 1536
private const val JPEG_QUALITY = 90
private const val PNG_QUALITY = 100
