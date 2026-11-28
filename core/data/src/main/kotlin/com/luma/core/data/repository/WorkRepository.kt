package com.luma.core.data.repository

import android.graphics.Bitmap
import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.data.scheduler.WorkScheduler
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.EffectRenderer
import com.luma.core.media.GifEncoder
import com.luma.core.model.LumaJson
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.EffectConfig
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.CutoutParams
import com.luma.core.model.work.FrameParams
import com.luma.core.model.work.GalleryBadge
import com.luma.core.model.work.GifParams
import com.luma.core.model.work.NewWork
import com.luma.core.model.work.SplitParams
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.MediaExporter
import com.luma.core.storage.StoreDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class WorkRepository(
    private val dao: CreativeWorkDao,
    private val media: MediaRepository,
    private val store: LumaFileStore,
    private val exporter: MediaExporter,
    private val scheduler: WorkScheduler,
) {
    fun observeAll(): Flow<List<WorkWithAssets>> = dao.observeAll()
    fun observe(id: Long): Flow<WorkWithAssets?> = dao.observe(id)
    fun observeForOriginal(assetId: Long): Flow<List<WorkWithAssets>> = dao.observeForOriginal(assetId)
    fun observeBadge(): Flow<GalleryBadge> = dao.observeBadge()
    suspend fun get(id: Long): WorkWithAssets? = dao.get(id)
    suspend fun markViewed(id: Long) = dao.markViewed(id)

    /**
     * Stores a camera photo: the original stays untouched in originals/. An effect camera also
     * renders a separate output; nine-grid and cutout cameras enqueue a background work instead.
     * Returns the work id, which may still be processing (see [WorkStatus]).
     */
    suspend fun finishPhoto(tempFile: File, camera: CameraProfile): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val (origRel, origFile) = store.newFile(StoreDir.ORIGINALS, "jpg", "cam_")
            tempFile.copyTo(origFile, overwrite = false)
            tempFile.delete()
            val original = media.register(origRel, MediaKind.IMAGE, OriginKind.CAMERA, "image/jpeg")
            when {
                camera.kind == CameraKind.SPLIT -> {
                    val layout = runCatching { LumaJson.parseToJsonElement(camera.configJson).jsonObject }.getOrNull()
                    val params = SplitParams(
                        original.id,
                        rows = layout?.get("rows")?.jsonPrimitive?.intOrNull ?: 3,
                        columns = layout?.get("columns")?.jsonPrimitive?.intOrNull ?: 3,
                    )
                    return@withContext enqueue(WorkKind.IMAGE_SPLIT, camera, LumaJson.encodeToString(SplitParams.serializer(), params), listOf(original.id))
                }
                camera.key == BuiltInCameraKey.CUTOUT -> {
                    val params = CutoutParams(original.id)
                    return@withContext enqueue(WorkKind.AI_STILL, camera, LumaJson.encodeToString(CutoutParams.serializer(), params), listOf(original.id))
                }
            }
            val outputs = mutableListOf<MediaAsset>()
            if (camera.kind == CameraKind.EFFECT) {
                val config = EffectConfig.parse(camera.configJson)
                val src = BitmapLoader.load(origFile, 3072)
                val rendered = EffectRenderer.apply(src, config)
                val (outRel, outFile) = store.newFile(StoreDir.OUTPUTS, "jpg", "fx_")
                BitmapLoader.saveJpeg(rendered, outFile)
                outputs += media.register(outRel, MediaKind.IMAGE, OriginKind.GENERATED, "image/jpeg", withThumbnail = false)
            }
            val id = dao.insert(
                NewWork(WorkKind.CAMERA_PHOTO, WorkStatus.COMPLETED, camera.id, camera.name, camera.configJson),
                listOf(original.id),
            )
            dao.complete(id, outputs.map { it.id }.ifEmpty { listOf(original.id) })
            id
        }
    }

    /**
     * Keeps a short GIF-camera clip as the original video. When live preview [frames] were captured
     * during the clip, the GIF is encoded from them right away (no video decoding); otherwise a
     * background work extracts frames from the clip.
     */
    suspend fun finishGifClip(tempFile: File, camera: CameraProfile, frames: List<Bitmap>, frameDelayMs: Int): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val (rel, file) = store.newFile(StoreDir.ORIGINALS, "mp4", "cam_")
            tempFile.copyTo(file, overwrite = false)
            tempFile.delete()
            val video = media.register(rel, MediaKind.VIDEO, OriginKind.CAMERA, "video/mp4")
            val params = GifParams(listOf(video.id), fps = (1000 / frameDelayMs.coerceAtLeast(50)), maxSide = 480, loop = true)
            val json = LumaJson.encodeToString(GifParams.serializer(), params)
            if (frames.size < 2) return@withContext enqueue(WorkKind.GIF, camera, json, listOf(video.id))

            val (gifRel, gifFile) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
            withContext(Dispatchers.Default) {
                gifFile.outputStream().buffered().use { os ->
                    val enc = GifEncoder(os, frames[0].width, frames[0].height, loop = true)
                    frames.forEach { enc.addFrame(it, frameDelayMs) }
                    enc.finish()
                }
            }
            val gif = media.register(gifRel, MediaKind.GIF, OriginKind.GENERATED, "image/gif", withThumbnail = false)
            val id = dao.insert(NewWork(WorkKind.GIF, WorkStatus.COMPLETED, camera.id, camera.name, camera.configJson, json), listOf(video.id))
            dao.complete(id, listOf(gif.id))
            id
        }
    }

    /** Registers a finished camera video recording as an original and a completed work. */
    suspend fun finishVideo(tempFile: File, camera: CameraProfile): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val (rel, file) = store.newFile(StoreDir.ORIGINALS, "mp4", "cam_")
            tempFile.copyTo(file, overwrite = false)
            tempFile.delete()
            val video = media.register(rel, MediaKind.VIDEO, OriginKind.CAMERA, "video/mp4")
            val id = dao.insert(NewWork(WorkKind.VIDEO, WorkStatus.COMPLETED, camera.id, camera.name, camera.configJson), listOf(video.id))
            dao.complete(id, listOf(video.id))
            id
        }
    }

    suspend fun createGif(params: GifParams): Long = enqueue(WorkKind.GIF, LumaJson.encodeToString(GifParams.serializer(), params), params.sourceAssetIds)

    suspend fun createSplit(params: SplitParams): Long =
        enqueue(WorkKind.IMAGE_SPLIT, LumaJson.encodeToString(SplitParams.serializer(), params), listOf(params.sourceAssetId))

    suspend fun createFrames(params: FrameParams): Long =
        enqueue(WorkKind.VIDEO_FRAMES, LumaJson.encodeToString(FrameParams.serializer(), params), listOf(params.sourceAssetId))

    /** Studio works have no camera; their title is localized from the work kind at display time. */
    private suspend fun enqueue(kind: WorkKind, json: String, inputs: List<Long>): Long {
        val id = dao.insert(NewWork(kind, WorkStatus.PROCESSING, null, null, "{}", json), inputs)
        scheduler.enqueue(id)
        return id
    }

    private suspend fun enqueue(kind: WorkKind, camera: CameraProfile, json: String, inputs: List<Long>): Long {
        val id = dao.insert(NewWork(kind, WorkStatus.PROCESSING, camera.id, camera.name, camera.configJson, json), inputs)
        scheduler.enqueue(id)
        return id
    }

    suspend fun retry(workId: Long) {
        dao.markProcessing(workId, retry = true)
        scheduler.enqueue(workId)
    }

    /** Re-enqueues works left in "processing" by a killed process (called at app start). */
    suspend fun recoverInterrupted() {
        dao.processingIds().forEach { scheduler.enqueue(it) }
    }

    /** Deletes the work and the output files nobody else references. Originals are kept. */
    suspend fun delete(workId: Long) {
        val orphans = dao.delete(workId)
        orphans.forEach { a ->
            if (a.origin == OriginKind.GENERATED) {
                media.delete(a)
            }
        }
    }

    suspend fun saveToGallery(asset: MediaAsset): LumaResult<Unit> = runLuma {
        exporter.saveToGallery(media.file(asset), asset.mimeType, media.file(asset).name)
        Unit
    }

    suspend fun saveAllToGallery(assets: List<MediaAsset>): LumaResult<Int> = runLuma {
        assets.forEach { exporter.saveToGallery(media.file(it), it.mimeType, media.file(it).name) }
        assets.size
    }

    fun shareIntent(assets: List<MediaAsset>) =
        exporter.shareIntent(assets.map { media.file(it) }, assets.firstOrNull()?.mimeType ?: "image/*")
}
