package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.common.runLuma
import android.graphics.Bitmap
import com.luma.core.data.scheduler.WorkScheduler
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.image.BitmapLoader
import com.luma.core.media.GifEncoder
import com.luma.core.model.LumaJson
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.camera.RecreateRules
import com.luma.core.model.edit.PhotoEditParams
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.media.ShareMime
import com.luma.core.model.photoset.CaptureResult
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.work.CutoutParams
import com.luma.core.model.work.GalleryBadge
import com.luma.core.model.work.StudioStats
import com.luma.core.model.work.GifParams
import com.luma.core.model.work.NewWork
import com.luma.core.model.work.SplitParams
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.MediaExporter
import com.luma.core.storage.StoreDir
import com.luma.core.workflow.parseWorkflow
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 创作任务仓库：负责拍摄/重制/编辑后的媒体落库、任务入队调度、中断恢复以及导出分享。 */
class WorkRepository(
    private val dao: CreativeWorkDao,
    private val sets: PhotoSetDao,
    private val media: MediaRepository,
    private val store: LumaFileStore,
    private val exporter: MediaExporter,
    private val scheduler: WorkScheduler,
) {
    /** 持续观察指定创作任务及其输入/输出资产状态。 */
    fun observe(id: Long): Flow<WorkWithAssets?> = dao.observe(id)

    /** 持续观察相册入口角标状态（未读/处理中数量）。 */
    fun observeBadge(): Flow<GalleryBadge> = dao.observeBadge()

    /** 持续观察工作室统计信息（进行中/失败/完成数等）。 */
    fun observeStudioStats(): Flow<StudioStats> = dao.observeStudioStats()

    /** 按 ID 查询单个创作任务详情。 */
    suspend fun get(id: Long): WorkWithAssets? = dao.get(id)

    /** 将指定创作任务标记为已查看。 */
    suspend fun markViewed(id: Long) = dao.markViewed(id)

    /** 将静态拍摄照片保存为新照片集；除原生标准相机外，其余相机均基于该原图发起后台创作任务。 */
    suspend fun finishPhoto(tempFile: File, camera: CameraProfile): LumaResult<CaptureResult> = runLuma {
        withContext(Dispatchers.IO) {
            val original = saveOriginal(tempFile, "jpg", MediaKind.IMAGE, "image/jpeg")
            val setId = sets.createForOriginal(original.id)
            val workId = if (camera.kind == CameraKind.STANDARD) null else startCreation(setId, original, camera)
            CaptureResult(setId, workId)
        }
    }

    /** 长按录制的视频直接保存为新照片集，原片即为该视频资产。 */
    suspend fun finishVideo(tempFile: File): LumaResult<CaptureResult> = runLuma {
        withContext(Dispatchers.IO) {
            val video = saveOriginal(tempFile, "mp4", MediaKind.VIDEO, "video/mp4")
            CaptureResult(sets.createForOriginal(video.id), null)
        }
    }

    /**
     * 将 GIF 相机录制的视频片段保存为照片集原图。若实时采集的预览帧 [frames] 足够（>=2 帧），
     * 则按对应的 [delaysMs] 立即在本地编码为 GIF；否则提交后台任务从视频中抽帧生成。
     */
    suspend fun finishGifClip(tempFile: File, camera: CameraProfile, frames: List<Bitmap>, delaysMs: List<Int>): LumaResult<CaptureResult> = runLuma {
        withContext(Dispatchers.IO) {
            val video = saveOriginal(tempFile, "mp4", MediaKind.VIDEO, "video/mp4")
            val setId = sets.createForOriginal(video.id)
            val params = GifParams(listOf(video.id), fps = 5, maxSide = 640, loop = true)
            val json = LumaJson.encodeToString(GifParams.serializer(), params)
            if (frames.size < 2) return@withContext CaptureResult(setId, enqueue(WorkKind.GIF, setId, camera, json, listOf(video.id)))

            val (gifRel, gifFile) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
            withContext(Dispatchers.Default) {
                val enc = GifEncoder(gifFile, frames[0].width, frames[0].height, loop = true)
                frames.forEachIndexed { i, frame -> enc.addFrame(frame, delaysMs.getOrElse(i) { 100 }) }
                enc.finish()
            }
            val gif = media.register(gifRel, MediaKind.GIF, OriginKind.GENERATED, "image/gif", photoSetId = setId, withThumbnail = false)
            val id = dao.insert(NewWork(setId, WorkKind.GIF, WorkStatus.COMPLETED, camera.id, camera.name, camera.configJson, json), listOf(video.id))
            dao.complete(id, listOf(gif.id))
            CaptureResult(setId, id)
        }
    }

    /** 使用指定 [camera] 对照片集中的现有条目 [item] 进行二次创作；产物归属同一照片集。 */
    suspend fun recreate(item: PhotoSetItem, camera: CameraProfile): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val source = PhotoSetItems.primaryAsset(item) ?: fail(LumaError.NO_SOURCE)
            ensure(RecreateRules.canRecreate(camera, source.kind), LumaError.UNSUPPORTED_WORK)
            startCreation(item.photoSetId, source, camera)
        }
    }

    /** 非破坏性地保存修图结果：生成新 JPEG 文件并在同一照片集下创建一条已完成的创作记录。 */
    suspend fun saveEditedPhoto(
        setId: Long,
        sourceAssetId: Long,
        edited: Bitmap,
        params: PhotoEditParams,
    ): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val (rel, file) = store.newFile(StoreDir.OUTPUTS, "jpg", "edit_")
            BitmapLoader.saveJpeg(edited, file)
            val asset = media.register(rel, MediaKind.IMAGE, OriginKind.GENERATED, "image/jpeg", photoSetId = setId, withThumbnail = false)
            val paramsJson = LumaJson.encodeToString(PhotoEditParams.serializer(), params)
            val workId = dao.insert(
                NewWork(setId, WorkKind.CAMERA_PHOTO, WorkStatus.COMPLETED, null, null, "{}", paramsJson),
                listOf(sourceAssetId),
            )
            dao.complete(workId, listOf(asset.id))
            workId
        }
    }

    /** 根据相机类型与配置路由创建对应的后台任务并提交调度。 */
    private suspend fun startCreation(setId: Long, source: MediaAsset, camera: CameraProfile): Long = when {
        camera.kind == CameraKind.SPLIT -> {
            val layout = runCatching { LumaJson.parseToJsonElement(camera.configJson).jsonObject }.getOrNull()
            val params = SplitParams(
                source.id,
                rows = layout?.get("rows")?.jsonPrimitive?.intOrNull ?: 3,
                columns = layout?.get("columns")?.jsonPrimitive?.intOrNull ?: 3,
                square = true,
            )
            enqueue(WorkKind.IMAGE_SPLIT, setId, camera, LumaJson.encodeToString(SplitParams.serializer(), params), listOf(source.id))
        }
        camera.kind == CameraKind.GIF -> {
            val params = GifParams(listOf(source.id), fps = 10, maxSide = 480, loop = true)
            enqueue(WorkKind.GIF, setId, camera, LumaJson.encodeToString(GifParams.serializer(), params), listOf(source.id))
        }
        parseWorkflow(camera.configJson) != null ->
            enqueue(WorkKind.AI_STILL, setId, camera, LumaJson.encodeToString(CutoutParams.serializer(), CutoutParams(source.id)), listOf(source.id))
        camera.key == BuiltInCameraKey.CUTOUT ->
            enqueue(WorkKind.AI_STILL, setId, camera, LumaJson.encodeToString(CutoutParams.serializer(), CutoutParams(source.id)), listOf(source.id))
        camera.kind == CameraKind.EFFECT -> enqueue(WorkKind.CAMERA_PHOTO, setId, camera, "{}", listOf(source.id))
        else -> fail(LumaError.UNSUPPORTED_WORK)
    }

    /** 将临时拍摄文件移入应用私有原图目录并注册到媒体库。 */
    private suspend fun saveOriginal(tempFile: File, ext: String, kind: MediaKind, mime: String): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.ORIGINALS, ext, "cam_")
        tempFile.copyTo(file, overwrite = false)
        tempFile.delete()
        return media.register(rel, kind, OriginKind.CAMERA, mime)
    }

    /** 插入一条 PROCESSING 状态的创作任务并交给 [WorkScheduler] 异步执行。 */
    private suspend fun enqueue(kind: WorkKind, setId: Long, camera: CameraProfile, json: String, inputs: List<Long>): Long {
        val id = dao.insert(NewWork(setId, kind, WorkStatus.PROCESSING, camera.id, camera.name, camera.configJson, json), inputs)
        scheduler.enqueue(id)
        return id
    }

    /** 重置失败任务状态为处理中并重新入队执行。 */
    suspend fun retry(workId: Long) {
        if (dao.retryFailed(workId)) scheduler.enqueue(workId, replaceFinishedAttempt = true)
    }

    /** 在应用启动时恢复因进程被杀而滞留在“处理中”状态的任务，重新提交到后台队列。 */
    suspend fun recoverInterrupted() {
        dao.processingIds().forEach { scheduler.enqueue(it) }
    }

    /** 将指定媒体资产批量导出保存到系统相册（MediaStore），返回成功数量。 */
    suspend fun saveAllToGallery(assets: List<MediaAsset>): LumaResult<Int> = runLuma {
        assets.forEach { exporter.saveToGallery(media.file(it), it.mimeType, media.file(it).name) }
        assets.size
    }

    /** 构造用于系统分享弹窗的 Intent。 */
    fun shareIntent(assets: List<MediaAsset>) =
        exporter.shareIntent(assets.map { media.file(it) }, ShareMime.of(assets.map { it.mimeType }))
}