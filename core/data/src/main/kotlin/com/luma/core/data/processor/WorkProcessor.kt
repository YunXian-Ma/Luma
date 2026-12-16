package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.creation.provider.RetryableImageRequest
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.common.lumaError
import com.luma.core.data.repository.MediaRepository
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.BitmapSplitter
import com.luma.core.image.EffectRenderer
import com.luma.core.image.PortraitCutout
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.image.workflow.WorkflowEngine
import com.luma.core.media.GifEncoder
import com.luma.core.workflow.SpriteSheet
import com.luma.core.media.VideoFrames
import com.luma.core.model.LumaJson
import com.luma.core.model.camera.EffectConfig
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.CutoutParams
import com.luma.core.model.work.FrameParams
import com.luma.core.model.work.GifParams
import com.luma.core.model.work.SplitParams
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val WORKFLOW_SOURCE_MAX_SIDE = 2048

/** 计算工作流输入原图加载时的最大边长限制：本地贴纸模式尽量保留模板要求的分辨率，其余模式统一限制为 2048px。 */
internal fun workflowSourceMaxSide(mode: CameraWorkflowMode, widthPx: Int?, heightPx: Int?): Int =
    if (mode == CameraWorkflowMode.LOCAL_STICKER) {
        maxOf(widthPx ?: Int.MAX_VALUE, heightPx ?: Int.MAX_VALUE)
    } else {
        WORKFLOW_SOURCE_MAX_SIDE
    }

/** 后台创作任务处理器：负责执行各类图像/视频加工任务，并通过 DAO 持久化任务状态与产物（写入任务所属照片集）。 */
class WorkProcessor(
    private val dao: CreativeWorkDao,
    private val media: MediaRepository,
    private val store: LumaFileStore,
    private val engine: WorkflowEngine,
    private val subjectSegmenter: SubjectSegmenter,
    private val remoteWorkflowRenderer: WorkflowImageRenderer? = null,
    private val remoteProcessingEnabled: () -> Boolean = { false },
) {
    private val workflowCaptureRenderer = WorkflowCaptureRenderer(engine, remoteWorkflowRenderer, remoteProcessingEnabled)

    /** 单次任务执行上下文；记录已注册的输出媒体，以便任务失败或被取消时统一清理回滚。 */
    private class Attempt(val w: WorkWithAssets) {
        val created = mutableListOf<MediaAsset>()
    }

    enum class Outcome { SUCCESS, RETRY, FAILURE }

    private val stickerPermit = Semaphore(1)

    /** 执行一次尝试并返回调度器所需的结果。 */
    suspend fun process(workId: Long, canRetry: Boolean): Outcome = withContext(Dispatchers.Default) {
        val w = dao.get(workId) ?: return@withContext Outcome.SUCCESS
        if (w.work.status == WorkStatus.COMPLETED) return@withContext Outcome.SUCCESS
        if (w.work.status == WorkStatus.FAILED) return@withContext Outcome.FAILURE
        val a = Attempt(w)
        try {
            val outputs = when (w.work.kind) {
                WorkKind.GIF -> listOf(buildGif(a))
                WorkKind.IMAGE_SPLIT -> split(a)
                WorkKind.VIDEO_FRAMES -> frames(a)
                WorkKind.AI_STILL -> if (parseWorkflow(w.work.cameraConfigSnapshotJson) != null) workflowStill(a) else listOf(cutout(a))
                WorkKind.CAMERA_PHOTO -> listOf(effect(a))
                else -> fail(LumaError.UNSUPPORTED_WORK)
            }
            if (!dao.complete(workId, outputs.map { it.id })) {
                // 若任务在执行期间已被用户删除，则清理这些孤立的输出文件
                media.discard(a.created)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { media.discard(a.created) }
            throw e
        } catch (e: Exception) {
            media.discard(a.created)
            if (e is RetryableImageRequest && canRetry) return@withContext Outcome.RETRY
            dao.markFailed(workId, e.lumaError.name)
            return@withContext Outcome.FAILURE
        }
        Outcome.SUCCESS
    }

    /** 将生成的文件注册到媒体库并记录到当前执行上下文中。 */
    private suspend fun output(a: Attempt, relPath: String, kind: MediaKind, mime: String): MediaAsset =
        media.register(relPath, kind, OriginKind.GENERATED, mime, photoSetId = a.w.work.photoSetId, withThumbnail = false)
            .also { a.created += it }

    /** 从媒体资源获取静态帧：图片直接解码加载，视频则提取第 0ms 首帧。 */
    private fun still(asset: MediaAsset, maxSide: Int): Bitmap = if (asset.kind == MediaKind.VIDEO) {
        VideoFrames.firstFrame(media.file(asset), maxSide) ?: fail(LumaError.NO_FRAMES)
    } else {
        BitmapLoader.load(media.file(asset), maxSide)
    }

    /** 根据多张图片或视频片段合成循环 GIF 动图。 */
    private suspend fun buildGif(a: Attempt): MediaAsset {
        val p = LumaJson.decodeFromString(GifParams.serializer(), a.w.work.parametersJson)
        val inputs = a.w.inputs
        ensure(inputs.isNotEmpty(), LumaError.NO_SOURCE)
        val fps = p.fps.coerceIn(1, 20)
        val delay = (1000f / fps / p.speed.coerceIn(0.25f, 4f)).toInt()
        val first = inputs.first()
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
        var encoder: GifEncoder? = null
        fun append(frame: Bitmap) {
            val active = encoder ?: GifEncoder(file, frame.width, frame.height, p.loop).also { encoder = it }
            active.addFrame(frame, delay)
        }
        try {
            if (first.kind == MediaKind.VIDEO) {
                val video = media.file(first)
                val duration = VideoFrames.info(video).durationMs
                val end = if (p.endMs > 0) minOf(p.endMs, duration) else duration
                val times = VideoFrames.intervalTimes(p.startMs, end, 1000L / fps, maxCount = 60)
                VideoFrames.forEachFrame(video, times, p.maxSide) { append(it) }
            } else {
                inputs.take(40).forEach {
                    val frame = BitmapLoader.load(media.file(it), p.maxSide)
                    try { append(frame) } finally { frame.recycle() }
                }
            }
            encoder?.finish() ?: fail(LumaError.NO_FRAMES)
        } finally {
            encoder?.close()
        }
        return output(a, rel, MediaKind.GIF, "image/gif")
    }

    /** 将原图按行列权重网格切分为多张子图（支持先裁剪为正方形）。 */
    private suspend fun split(a: Attempt): List<MediaAsset> {
        val p = LumaJson.decodeFromString(SplitParams.serializer(), a.w.work.parametersJson)
        val source = a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val loaded = still(source, 4096)
        val src = if (p.square) BitmapLoader.cropSquare(loaded) else loaded
        val tiles = BitmapSplitter.split(src, p.rows.coerceIn(1, 9), p.columns.coerceIn(1, 9), p.rowWeights, p.columnWeights)
        return tiles.map { saveJpeg(a, it, "tile_") }
    }

    /** 按指定时间点、均匀序列或固定间隔从视频中抽取多帧静态图。 */
    private suspend fun frames(a: Attempt): List<MediaAsset> {
        val p = LumaJson.decodeFromString(FrameParams.serializer(), a.w.work.parametersJson)
        val video = media.file(a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE))
        val info = VideoFrames.info(video)
        val end = if (p.endMs > 0) minOf(p.endMs, info.durationMs) else info.durationMs
        val times = when (p.mode) {
            "timepoints" -> p.timesMs
            "sequence" -> {
                val n = p.count.coerceIn(2, 30)
                List(n) { i -> p.startMs + (end - p.startMs) * i / (n - 1) }
            }
            else -> VideoFrames.intervalTimes(p.startMs, end, p.intervalMs)
        }
        val outputs = mutableListOf<MediaAsset>()
        VideoFrames.forEachFrame(video, times, 1080) { frame -> outputs += saveJpeg(a, frame, "frame_") }
        ensure(outputs.isNotEmpty(), LumaError.NO_FRAMES)
        return outputs
    }

    /** 执行独立的人像主体抠图并保存为带透明通道的 PNG。 */
    private suspend fun cutout(a: Attempt): MediaAsset {
        val p = LumaJson.decodeFromString(CutoutParams.serializer(), a.w.work.parametersJson)
        val source = a.w.inputs.firstOrNull { it.id == p.sourceAssetId } ?: a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val cut = PortraitCutout.cut(still(source, 2048), subjectSegmenter)
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "png", "cut_")
        BitmapLoader.savePng(cut, file)
        return output(a, rel, MediaKind.IMAGE, "image/png")
    }

    /** 在拍摄原图上执行相机预设的工作流渲染，并根据配置决定是否切分雪碧图或编码为 GIF。 */
    private suspend fun workflowStill(a: Attempt): List<MediaAsset> {
        val workflow = parseWorkflow(a.w.work.cameraConfigSnapshotJson) ?: fail(LumaError.WORKFLOW_INVALID)
        val p = LumaJson.decodeFromString(CutoutParams.serializer(), a.w.work.parametersJson)
        val source = a.w.inputs.firstOrNull { it.id == p.sourceAssetId } ?: a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        return if (workflow.mode == CameraWorkflowMode.LOCAL_STICKER) {
            stickerPermit.withPermit { renderWorkflow(a, source, workflow) }
        } else renderWorkflow(a, source, workflow)
    }

    private suspend fun renderWorkflow(a: Attempt, source: MediaAsset, workflow: CameraWorkflow): List<MediaAsset> {
        workflowCaptureRenderer.requireAvailable(workflow)
        val captured = still(source, workflowSourceMaxSide(workflow.mode, source.widthPx, source.heightPx))
        var rendered: Bitmap? = null
        return try {
            val result = workflowCaptureRenderer.render(captured, workflow)
            rendered = result
            when {
                workflow.shouldSplitSpriteSheet -> {
                    val layout = workflow.sprite ?: fail(LumaError.WORKFLOW_INVALID)
                    if (workflow.shouldEncodeGif) {
                        listOf(saveSpriteGif(a, result, layout))
                    } else {
                        val frames = sliceSpriteSheet(result, layout)
                        try {
                            frames.map { saveJpeg(a, it, "frame_") }
                        } finally {
                            // 每一帧保存完成后统一回收切片位图
                            frames.forEach(Bitmap::recycle)
                        }
                    }
                }
                workflow.shouldEncodeGif -> listOf(saveSingleFrameGif(a, result, workflow.sprite?.frameMs ?: DEFAULT_GIF_FRAME_MS))
                else -> listOf(saveJpeg(a, result, "wf_"))
            }
        } finally {
            // 仅当渲染产物与原图不是同一个实例时回收，避免重复 recycle
            rendered?.takeIf { it !== captured }?.recycle()
            captured.recycle()
        }
    }

    /** 为普通相机拍摄照片应用预设滤镜/特效配置并保存为 JPEG。 */
    private suspend fun effect(a: Attempt): MediaAsset {
        val source = a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val rendered = EffectRenderer.apply(still(source, 3072), EffectConfig.parse(a.w.work.cameraConfigSnapshotJson))
        return saveJpeg(a, rendered, "fx_")
    }

    /** 将 AI 生成的动画雪碧图按网格切分后编码为循环播放的 GIF。 */
    private suspend fun saveSpriteGif(a: Attempt, sheet: Bitmap, layout: SpriteSheet): MediaAsset {
        val frames = sliceSpriteSheet(sheet, layout)
        try {
            val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "aigif_")
            val encoder = GifEncoder(file, frames[0].width, frames[0].height, loop = true)
            frames.forEach { encoder.addFrame(it, layout.frameMs) }
            encoder.finish()
            return output(a, rel, MediaKind.GIF, "image/gif")
        } finally {
            frames.forEach(Bitmap::recycle)
        }
    }

    /** 将单帧位图编码为单帧循环 GIF。 */
    private suspend fun saveSingleFrameGif(a: Attempt, frame: Bitmap, frameMs: Int): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "aigif_")
        val encoder = GifEncoder(file, frame.width, frame.height, loop = true)
        encoder.addFrame(frame, frameMs)
        encoder.finish()
        return output(a, rel, MediaKind.GIF, "image/gif")
    }

    /** 将位图保存为 JPEG 并注册到输出媒体库。 */
    private suspend fun saveJpeg(a: Attempt, bmp: Bitmap, prefix: String): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "jpg", prefix)
        BitmapLoader.saveJpeg(bmp, file)
        return output(a, rel, MediaKind.IMAGE, "image/jpeg")
    }

    private companion object {
        const val DEFAULT_GIF_FRAME_MS = 140
    }
}