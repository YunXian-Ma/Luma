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

/** 将本地 Bitmap 编码为可供远程图像模型使用的 Data URL（可选保留透明通道）。 */
fun interface WorkflowImageInputEncoder {
    /** 将位图编码为不透明的 Data URL（通常为 JPEG）。 */
    suspend fun dataUrl(bitmap: Bitmap): String

    /** 将位图编码为保留 Alpha 透明通道的 Data URL（通常为 PNG）。 */
    suspend fun dataUrlWithAlpha(bitmap: Bitmap): String = dataUrl(bitmap)
}

/** 已编码为模型输入格式的图像数据，包含 Data URL、编码时的像素尺寸以及可选的模板亮度指纹网格。 */
class EncodedImage(val dataUrl: String, val width: Int, val height: Int, val fingerprint: FloatArray? = null)

/** 根据资源 ID 加载并编码工作流参考图的数据源。 */
fun interface WorkflowAssetImageSource {
    suspend fun image(assetId: Long): EncodedImage
}

/** 已安装的 AI 场景提示词数据源，可通过参考图资源 ID 或纯提示词包 Key 查询。 */
fun interface AIReferencePromptSource {
    /** 根据参考图资源 ID 获取对应的场景提示词。 */
    fun promptFor(assetId: Long): String?

    /** 纯提示词 AI 相机不依赖参考图资源 ID，而是通过相机包 Key 加载场景提示词。 */
    fun promptForPack(cameraKey: String): String? = null
}

/** 相机工作流图像渲染器接口，将拍摄原图按工作流配置渲染为成片。 */
interface WorkflowImageRenderer {
    suspend fun render(source: Bitmap, workflow: CameraWorkflow): Bitmap
}

/**
 * 远程 AI 相机渲染器：根据工作流配置选择用户原图的预处理方式（整图/人像抠图/人脸裁剪）、
 * 可选参考图输入、场景提示词来源以及输出尺寸/雪碧图网格布局，并调用图像生成模型。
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
        // 1. 按优先级解析场景提示词：纯提示词包 > 参考图资源映射 > 工作流内嵌生成提示词
        val scene = when {
            promptPackKey != null -> scenePrompts.promptForPack(promptPackKey)
                ?.takeIf(String::isNotBlank) ?: fail(LumaError.ASSET_FAILED)
            templateId != null -> scenePrompts.promptFor(templateId)
                ?.takeIf(String::isNotBlank) ?: workflow.generationPrompt.orEmpty()
            else -> workflow.generationPrompt.orEmpty()
        }
        // 2. 根据 aiInputMode 提取用户主体图像（整图、人像抠图或人脸裁剪）并编码为 Data URL
        val identity = identityImage(source, workflow.aiInputMode)
        val template = if (workflow.shouldIncludeReferenceImage) {
            assetImages.image(templateId ?: fail(LumaError.AI_RESPONSE_INVALID))
        } else {
            null
        }
        // 3. 计算模型支持的目标输出尺寸（优先匹配模板宽高比，其次雪碧图布局，最后原图宽高比）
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
        // 无参考模板图时直接单图生成并返回结果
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

        // 有参考模板图时执行带“模板原样回传检测”的生成与重试
        repeat(ECHO_RETRIES + 1) { attempt ->
            val result = imageClient.generate(
                ImageGenerationRequest(
                    prompt = if (attempt == 0) prompt else prompt + ECHO_REMINDER,
                    width = width,
                    height = height,
                    referenceImageDataUrls = listOf(identity, template.dataUrl),
                ),
            )
            // 模型有时会直接把模板图原封不动吐回来而未替换人物，检测到回传时回收旧图并带强化提示词重试
            if (!isTemplateEcho(result, template.fingerprint)) return result
            result.recycle()
        }
        fail(LumaError.AI_RESPONSE_INVALID)
    }

    /** 根据输入模式提取用户身份参考图：整图、人像抠图或人脸裁剪（未检测到人脸时回退到人像抠图）。 */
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
                    // 裁剪出的独立位图用完立即回收，避免大图中途占用原生内存
                    if (face !== source) face.recycle()
                }
            }
        }
    }

    /** 对人像进行主体抠图并编码为带透明通道的 PNG Data URL，编码后回收临时抠图位图。 */
    private suspend fun cutoutImage(source: Bitmap): String {
        val cutout = PortraitCutout.cut(source, subjectSegmenter)
        try {
            return imageEncoder.dataUrlWithAlpha(cutout)
        } finally {
            cutout.recycle()
        }
    }
}

/** 计算位图的 32×32 平均亮度网格（值域 0..1），用于区分“原样回传的同一张图”和“重新绘制的结果图”。 */
internal fun luminanceFingerprint(bitmap: Bitmap): FloatArray {
    val small = Bitmap.createScaledBitmap(bitmap, FINGERPRINT_SIDE, FINGERPRINT_SIDE, true)
    try {
        val pixels = IntArray(FINGERPRINT_SIDE * FINGERPRINT_SIDE)
        small.getPixels(pixels, 0, FINGERPRINT_SIDE, 0, 0, FINGERPRINT_SIDE, FINGERPRINT_SIDE)
        return FloatArray(pixels.size) { i ->
            val p = pixels[i]
            // 使用 ITU-R BT.601 亮度公式 Y = 0.299R + 0.587G + 0.114B 归一化到 [0, 1]
            (0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)) / 255f
        }
    } finally {
        if (small !== bitmap) small.recycle()
    }
}

/**
 * 判断 [result] 是否是模板图被原样返回：如果每个网格单元的亮度差都在重编码噪声阈值 [ECHO_MAX_CELL_DELTA] 内，
 * 则判定为未发生实质重绘（真正的换脸/重绘至少会在人物区域产生明显亮度变化）。
 */
internal fun isTemplateEcho(result: Bitmap, templateFingerprint: FloatArray?): Boolean {
    if (templateFingerprint == null) return false
    val fingerprint = luminanceFingerprint(result)
    return fingerprint.indices.all { kotlin.math.abs(fingerprint[it] - templateFingerprint[it]) < ECHO_MAX_CELL_DELTA }
}

/** 将任意宽高比映射到图像生成模型支持的标准尺寸档位（横图 / 竖图 / 方图）。 */
private fun supportedModelSize(width: Int, height: Int): Pair<Int, Int> {
    val aspect = width.toFloat() / height
    return when {
        aspect > 1.25f -> 1536 to 1024
        aspect < 0.9f -> 1024 to 1536
        else -> 1024 to 1024
    }
}

/** 本地工作流图像编码器：为普通照片/模板编码 JPEG，为透明抠图编码 PNG，供图像模型作为参考输入。 */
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

/** 将位图按最大边长缩放并压缩为 Base64 Data URL，同时确保缩放生成的临时位图被及时回收。 */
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

/** 若位图最长边超过 [maxSide]，按等比缩小至不超过 [maxSide]；否则直接复用原位图引用。 */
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

/** 模板图常包含文字与精细构图需要模型复现，因此允许以更高分辨率（1536px）传输。 */
private const val TEMPLATE_INPUT_MAX_SIDE = 1536
private const val JPEG_QUALITY = 90
private const val FINGERPRINT_SIDE = 32
private const val ECHO_MAX_CELL_DELTA = 0.08f
private const val ECHO_RETRIES = 1
private const val ECHO_REMINDER =
    "\n\n注意：上一次的输出与参考图 2 一模一样，没有替换任何人。这一次必须重新绘制，把模板里每一个目标角色的脸都换成参考图 1 的人。"
private const val PNG_QUALITY = 100
