package com.luma.core.data.processor

import android.graphics.Bitmap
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
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.parseWorkflow
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val WORKFLOW_SOURCE_MAX_SIDE = 2048

internal fun workflowSourceMaxSide(mode: CameraWorkflowMode, widthPx: Int?, heightPx: Int?): Int =
    if (mode == CameraWorkflowMode.LOCAL_STICKER) {
        maxOf(widthPx ?: Int.MAX_VALUE, heightPx ?: Int.MAX_VALUE)
    } else {
        WORKFLOW_SOURCE_MAX_SIDE
    }

/** Runs background creations and writes their status and outputs (into the work's set) through the DAO. */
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

    /** One run of a work; remembers the outputs registered so far so a failed run can discard them. */
    private class Attempt(val w: WorkWithAssets) {
        val created = mutableListOf<MediaAsset>()
    }

    /** Returns true when the work ended in a terminal state (completed or failed). */
    suspend fun process(workId: Long): Boolean = withContext(Dispatchers.Default) {
        val w = dao.get(workId) ?: return@withContext true
        if (w.work.status == WorkStatus.COMPLETED) return@withContext true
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
                // The work was deleted while it ran; nothing will ever reference these outputs.
                media.discard(a.created)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { media.discard(a.created) }
            throw e
        } catch (e: Throwable) {
            media.discard(a.created)
            dao.markFailed(workId, e.lumaError.name)
        }
        true
    }

    private suspend fun output(a: Attempt, relPath: String, kind: MediaKind, mime: String): MediaAsset =
        media.register(relPath, kind, OriginKind.GENERATED, mime, photoSetId = a.w.work.photoSetId, withThumbnail = false)
            .also { a.created += it }

    /** A still from [asset]: the image itself or a video's first frame. */
    private fun still(asset: MediaAsset, maxSide: Int): Bitmap = if (asset.kind == MediaKind.VIDEO) {
        VideoFrames.extract(media.file(asset), listOf(0L), maxSide).firstOrNull() ?: fail(LumaError.NO_FRAMES)
    } else {
        BitmapLoader.load(media.file(asset), maxSide)
    }

    private suspend fun buildGif(a: Attempt): MediaAsset {
        val p = LumaJson.decodeFromString(GifParams.serializer(), a.w.work.parametersJson)
        val inputs = a.w.inputs
        ensure(inputs.isNotEmpty(), LumaError.NO_SOURCE)
        val frames = mutableListOf<Bitmap>()
        val fps = p.fps.coerceIn(1, 20)
        val delay = (1000f / fps / p.speed.coerceIn(0.25f, 4f)).toInt()
        val first = inputs.first()
        if (first.kind == MediaKind.VIDEO) {
            val info = VideoFrames.info(media.file(first))
            val end = if (p.endMs > 0) minOf(p.endMs, info.durationMs) else info.durationMs
            val times = VideoFrames.intervalTimes(p.startMs, end, 1000L / fps, maxCount = 60)
            frames += VideoFrames.extract(media.file(first), times, p.maxSide)
        } else {
            inputs.take(40).forEach { frames += BitmapLoader.load(media.file(it), p.maxSide) }
        }
        ensure(frames.isNotEmpty(), LumaError.NO_FRAMES)
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
        val enc = GifEncoder(file, frames[0].width, frames[0].height, p.loop)
        frames.forEach { enc.addFrame(it, delay) }
        enc.finish()
        return output(a, rel, MediaKind.GIF, "image/gif")
    }

    private suspend fun split(a: Attempt): List<MediaAsset> {
        val p = LumaJson.decodeFromString(SplitParams.serializer(), a.w.work.parametersJson)
        val source = a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val loaded = still(source, 4096)
        val src = if (p.square) BitmapLoader.cropSquare(loaded) else loaded
        val tiles = BitmapSplitter.split(src, p.rows.coerceIn(1, 9), p.columns.coerceIn(1, 9), p.rowWeights, p.columnWeights)
        return tiles.map { saveJpeg(a, it, "tile_") }
    }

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
        val bitmaps = VideoFrames.extract(video, times)
        ensure(bitmaps.isNotEmpty(), LumaError.NO_FRAMES)
        return bitmaps.map { saveJpeg(a, it, "frame_") }
    }

    private suspend fun cutout(a: Attempt): MediaAsset {
        val p = LumaJson.decodeFromString(CutoutParams.serializer(), a.w.work.parametersJson)
        val source = a.w.inputs.firstOrNull { it.id == p.sourceAssetId } ?: a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val cut = PortraitCutout.cut(still(source, 2048), subjectSegmenter)
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "png", "cut_")
        BitmapLoader.savePng(cut, file)
        return output(a, rel, MediaKind.IMAGE, "image/png")
    }

    /** A camera preset's workflow rendered over its captured source, then optionally split or GIF-encoded. */
    private suspend fun workflowStill(a: Attempt): List<MediaAsset> {
        val workflow = parseWorkflow(a.w.work.cameraConfigSnapshotJson) ?: fail(LumaError.WORKFLOW_INVALID)
        val p = LumaJson.decodeFromString(CutoutParams.serializer(), a.w.work.parametersJson)
        val source = a.w.inputs.firstOrNull { it.id == p.sourceAssetId } ?: a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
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
                            frames.forEach(Bitmap::recycle)
                        }
                    }
                }
                workflow.shouldEncodeGif -> listOf(saveSingleFrameGif(a, result, workflow.sprite?.frameMs ?: DEFAULT_GIF_FRAME_MS))
                else -> listOf(saveJpeg(a, result, "wf_"))
            }
        } finally {
            rendered?.takeIf { it !== captured }?.recycle()
            captured.recycle()
        }
    }

    private suspend fun effect(a: Attempt): MediaAsset {
        val source = a.w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val rendered = EffectRenderer.apply(still(source, 3072), EffectConfig.parse(a.w.work.cameraConfigSnapshotJson))
        return saveJpeg(a, rendered, "fx_")
    }

    /** An AI animation sheet becomes a looping GIF, one frame per cell. */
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

    private suspend fun saveSingleFrameGif(a: Attempt, frame: Bitmap, frameMs: Int): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "aigif_")
        val encoder = GifEncoder(file, frame.width, frame.height, loop = true)
        encoder.addFrame(frame, frameMs)
        encoder.finish()
        return output(a, rel, MediaKind.GIF, "image/gif")
    }

    private suspend fun saveJpeg(a: Attempt, bmp: Bitmap, prefix: String): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "jpg", prefix)
        BitmapLoader.saveJpeg(bmp, file)
        return output(a, rel, MediaKind.IMAGE, "image/jpeg")
    }

    private companion object {
        const val DEFAULT_GIF_FRAME_MS = 140
    }
}