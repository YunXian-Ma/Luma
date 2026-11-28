package com.luma.core.data.repository

import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.data.scheduler.WorkScheduler
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.EffectRenderer
import com.luma.core.model.LumaJson
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.EffectConfig
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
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
     * Stores a camera photo: the original stays untouched in originals/, and an effect camera
     * additionally renders a separate output file. Returns the completed work id.
     */
    suspend fun finishPhoto(tempFile: File, camera: CameraProfile): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val (origRel, origFile) = store.newFile(StoreDir.ORIGINALS, "jpg", "cam_")
            tempFile.copyTo(origFile, overwrite = false)
            tempFile.delete()
            val original = media.register(origRel, MediaKind.IMAGE, OriginKind.CAMERA, "image/jpeg")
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

    suspend fun createGif(params: GifParams): Long = enqueue(WorkKind.GIF, "GIF 动图", LumaJson.encodeToString(GifParams.serializer(), params), params.sourceAssetIds)

    suspend fun createSplit(params: SplitParams): Long =
        enqueue(WorkKind.IMAGE_SPLIT, "图片切块", LumaJson.encodeToString(SplitParams.serializer(), params), listOf(params.sourceAssetId))

    suspend fun createFrames(params: FrameParams): Long =
        enqueue(WorkKind.VIDEO_FRAMES, "视频抽帧", LumaJson.encodeToString(FrameParams.serializer(), params), listOf(params.sourceAssetId))

    private suspend fun enqueue(kind: WorkKind, name: String, json: String, inputs: List<Long>): Long {
        val id = dao.insert(NewWork(kind, WorkStatus.PROCESSING, null, name, "{}", json), inputs)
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
