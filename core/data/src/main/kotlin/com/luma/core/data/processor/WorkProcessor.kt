package com.luma.core.data.processor

import com.luma.core.data.repository.MediaRepository
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.BitmapSplitter
import com.luma.core.image.PortraitCutout
import com.luma.core.media.GifEncoder
import com.luma.core.media.VideoFrames
import com.luma.core.model.LumaJson
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.CutoutParams
import com.luma.core.model.work.FrameParams
import com.luma.core.model.work.GifParams
import com.luma.core.model.work.SplitParams
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.common.lumaError

/** Runs GIF / split / frame-extraction works and writes their status through the DAO. */
class WorkProcessor(
    private val dao: CreativeWorkDao,
    private val media: MediaRepository,
    private val store: LumaFileStore,
) {
    /** Returns true when the work ended in a terminal state (completed or failed). */
    suspend fun process(workId: Long): Boolean = withContext(Dispatchers.Default) {
        val w = dao.get(workId) ?: return@withContext true
        if (w.work.status == WorkStatus.COMPLETED) return@withContext true
        val created = mutableListOf<MediaAsset>()
        try {
            val outputs = when (w.work.kind) {
                WorkKind.GIF -> listOf(buildGif(w.work.parametersJson, w.inputs))
                WorkKind.IMAGE_SPLIT -> split(w.work.parametersJson, w.inputs)
                WorkKind.VIDEO_FRAMES -> frames(w.work.parametersJson, w.inputs)
                WorkKind.AI_STILL -> listOf(cutout(w.work.parametersJson, w.inputs))
                else -> fail(LumaError.UNSUPPORTED_WORK)
            }
            created += outputs
            dao.complete(workId, outputs.map { it.id })
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            created.forEach { removeFile(it) }
            throw e
        } catch (e: Throwable) {
            created.forEach { removeFile(it) }
            dao.markFailed(workId, e.lumaError.name)
        }
        true
    }

    private fun removeFile(asset: MediaAsset) = store.delete(asset.storagePath)

    private suspend fun output(relPath: String, kind: MediaKind, mime: String) =
        media.register(relPath, kind, OriginKind.GENERATED, mime, withThumbnail = false)

    private suspend fun buildGif(json: String, inputs: List<MediaAsset>): MediaAsset {
        val p = LumaJson.decodeFromString(GifParams.serializer(), json)
        ensure(inputs.isNotEmpty(), LumaError.NO_SOURCE)
        val frames = mutableListOf<android.graphics.Bitmap>()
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
        val w = frames[0].width
        val h = frames[0].height
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
        file.outputStream().buffered().use { os ->
            val enc = GifEncoder(os, w, h, p.loop)
            frames.forEach { enc.addFrame(it, delay) }
            enc.finish()
        }
        return output(rel, MediaKind.GIF, "image/gif")
    }

    private suspend fun split(json: String, inputs: List<MediaAsset>): List<MediaAsset> {
        val p = LumaJson.decodeFromString(SplitParams.serializer(), json)
        val src = BitmapLoader.load(media.file(inputs.first()), 4096)
        val tiles = BitmapSplitter.split(src, p.rows.coerceIn(1, 9), p.columns.coerceIn(1, 9), p.rowWeights, p.columnWeights)
        return tiles.map { tile -> saveJpeg(tile, "tile_") }
    }

    private suspend fun frames(json: String, inputs: List<MediaAsset>): List<MediaAsset> {
        val p = LumaJson.decodeFromString(FrameParams.serializer(), json)
        val video = media.file(inputs.first())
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
        return bitmaps.map { saveJpeg(it, "frame_") }
    }

    private suspend fun cutout(json: String, inputs: List<MediaAsset>): MediaAsset {
        val p = LumaJson.decodeFromString(CutoutParams.serializer(), json)
        val source = inputs.firstOrNull { it.id == p.sourceAssetId } ?: inputs.first()
        val src = BitmapLoader.load(media.file(source), 2048)
        val cut = PortraitCutout.cut(src)
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "png", "cut_")
        BitmapLoader.savePng(cut, file)
        return output(rel, MediaKind.IMAGE, "image/png")
    }

    private suspend fun saveJpeg(bmp: android.graphics.Bitmap, prefix: String): MediaAsset {
        val (rel, file: File) = store.newFile(StoreDir.OUTPUTS, "jpg", prefix)
        BitmapLoader.saveJpeg(bmp, file)
        return output(rel, MediaKind.IMAGE, "image/jpeg")
    }
}
