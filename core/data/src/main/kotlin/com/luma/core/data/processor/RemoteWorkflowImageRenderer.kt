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
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.WorkflowJson
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface WorkflowImageInputEncoder {
    suspend fun dataUrl(bitmap: Bitmap): String

    suspend fun dataUrlWithAlpha(bitmap: Bitmap): String = dataUrl(bitmap)
}

fun interface WorkflowAssetImageSource {
    suspend fun dataUrl(assetId: Long): String
}

fun interface AIReferencePromptSource {
    fun promptFor(assetId: Long): String?
}

interface WorkflowImageRenderer {
    suspend fun render(source: Bitmap, workflow: CameraWorkflow, cameraName: String): Bitmap
}

/** Encodes app-private photo/material references and asks the configured image model for one still. */
class RemoteWorkflowImageRenderer(
    private val imageClient: ImageModelClient,
    private val prompts: Prompts,
    private val imageEncoder: WorkflowImageInputEncoder,
    private val assetImages: WorkflowAssetImageSource,
    private val aiReferencePrompts: AIReferencePromptSource,
    private val subjectSegmenter: SubjectSegmenter,
) : WorkflowImageRenderer {
    override suspend fun render(source: Bitmap, workflow: CameraWorkflow, cameraName: String): Bitmap {
        val prompt = when (workflow.mode) {
            CameraWorkflowMode.AI_CREATIVE -> {
                val referenceAssetId = workflow.referenceImageAssetId ?: fail(LumaError.AI_RESPONSE_INVALID)
                aiReferencePrompts.promptFor(referenceAssetId)?.takeIf(String::isNotBlank)
                    ?: fail(LumaError.AI_RESPONSE_INVALID)
            }
            CameraWorkflowMode.LEGACY_AI_WORKFLOW ->
                prompts.cameraRenderPrompt(cameraName, "Apply the stored camera workflow faithfully.", WorkflowJson.encodeToString(CameraWorkflow.serializer(), workflow))
            CameraWorkflowMode.LOCAL_STICKER -> fail(LumaError.UNSUPPORTED_WORK)
        }
        var targetWidth = source.width
        var targetHeight = source.height
        val references = when (workflow.mode) {
            CameraWorkflowMode.AI_CREATIVE -> {
                val referenceAssetId = workflow.referenceImageAssetId ?: fail(LumaError.AI_RESPONSE_INVALID)
                val cutout = PortraitCutout.cut(source, subjectSegmenter)
                try {
                    targetWidth = cutout.width
                    targetHeight = cutout.height
                    listOf(imageEncoder.dataUrlWithAlpha(cutout), assetImages.dataUrl(referenceAssetId))
                } finally {
                    cutout.recycle()
                }
            }
            CameraWorkflowMode.LEGACY_AI_WORKFLOW -> buildList {
                add(imageEncoder.dataUrl(source))
                workflow.nodes.filterIsInstance<AssetNode>().forEach { node ->
                    add(assetImages.dataUrl(node.assetId))
                }
            }
            CameraWorkflowMode.LOCAL_STICKER -> fail(LumaError.UNSUPPORTED_WORK)
        }
        return imageClient.generate(
            ImageGenerationRequest(
                prompt = prompt,
                width = targetWidth,
                height = targetHeight,
                referenceImageDataUrls = references,
            ),
        )
    }
}

/** JPEG-encodes captured photos and PNG-encodes transparent workflow assets for model input. */
class LocalWorkflowImageEncoder(
    private val assetFile: suspend (Long) -> File?,
) : WorkflowImageInputEncoder, WorkflowAssetImageSource {
    constructor(assets: AssetManager) : this(assets::file)

    override suspend fun dataUrl(bitmap: Bitmap): String = encodeWorkflowInputImage(bitmap, preserveAlpha = false)

    override suspend fun dataUrlWithAlpha(bitmap: Bitmap): String = encodeWorkflowInputImage(bitmap, preserveAlpha = true)

    override suspend fun dataUrl(assetId: Long): String = withContext(Dispatchers.IO) {
        val file = assetFile(assetId) ?: fail(LumaError.READ_FAILED)
        if (!file.isFile) fail(LumaError.READ_FAILED)
        val bitmap = BitmapLoader.load(file, WORKFLOW_INPUT_MAX_SIDE)
        val encoded = ByteArrayOutputStream().use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out)) fail(LumaError.READ_FAILED)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
        bitmap.recycle()
        "data:image/png;base64,$encoded"
    }

}

internal suspend fun encodeWorkflowInputImage(bitmap: Bitmap, preserveAlpha: Boolean): String =
    withContext(Dispatchers.IO) {
        val resized = resizeWorkflowInput(bitmap, WORKFLOW_INPUT_MAX_SIDE)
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
private const val JPEG_QUALITY = 86
private const val PNG_QUALITY = 100
