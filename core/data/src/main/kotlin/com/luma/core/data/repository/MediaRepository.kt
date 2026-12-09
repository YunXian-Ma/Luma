package com.luma.core.data.repository

import android.net.Uri
import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.database.dao.MediaAssetDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.image.BitmapLoader
import com.luma.core.media.VideoFrames
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.NewMediaAsset
import com.luma.core.model.media.OriginKind
import com.luma.core.model.photoset.PhotoTimelineEntry
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** 媒体资产仓库：管理原图、导入素材及生成产物的元信息注册、缩略图生成、文件解析与孤儿清理。 */
class MediaRepository(
    private val dao: MediaAssetDao,
    private val store: LumaFileStore,
    private val sets: PhotoSetDao,
) {
    /** 按 ID 查询媒体资产元信息。 */
    suspend fun get(id: Long): MediaAsset? = dao.get(id)

    /** 持续观察“原图”时间线条目。 */
    fun observeOriginalPhotos(): Flow<List<PhotoTimelineEntry>> = dao.observeOriginalPhotos()

    /** 持续观察“瞬间/时刻”时间线条目。 */
    fun observeMomentPhotos(): Flow<List<PhotoTimelineEntry>> = dao.observeMomentPhotos()

    /** 将相对存储路径解析为本地 [File]。 */
    fun file(path: String): File = store.resolve(path)

    /** 获取指定媒体资产对应的本地 [File]。 */
    fun file(asset: MediaAsset): File = store.resolve(asset.storagePath)

    /** 将已位于应用私有存储中的文件（相机拍摄或后台生成产物）提取宽高/时长/缩略图并注册到数据库。 */
    suspend fun register(
        relativePath: String,
        kind: MediaKind,
        origin: OriginKind,
        mime: String,
        photoSetId: Long? = null,
        withThumbnail: Boolean = origin != OriginKind.GENERATED,
    ): MediaAsset = withContext(Dispatchers.IO) {
        val file = store.resolve(relativePath)
        var w: Int? = null
        var h: Int? = null
        var duration: Long? = null
        when (kind) {
            MediaKind.VIDEO -> runCatching { VideoFrames.info(file) }.getOrNull()?.let { w = it.width; h = it.height; duration = it.durationMs }
            else -> runCatching { BitmapLoader.bounds(file) }.getOrNull()?.let { w = it.first; h = it.second }
        }
        val thumb = if (withThumbnail) makeThumbnail(file, kind) else null
        val id = dao.insert(
            NewMediaAsset(
                kind = kind, origin = origin, storagePath = relativePath, thumbnailPath = thumb, mimeType = mime,
                widthPx = w, heightPx = h, durationMs = duration, fileSizeBytes = file.length(),
                capturedAt = if (origin == OriginKind.CAMERA) System.currentTimeMillis() else null,
                photoSetId = photoSetId,
            ),
        )
        dao.get(id)!!
    }

    /** 为图片或视频生成 JPEG 缩略图并保存到缩略图目录。 */
    private fun makeThumbnail(file: File, kind: MediaKind): String? = runCatching {
        val bmp = when (kind) {
            MediaKind.VIDEO -> VideoFrames.extract(file, listOf(0L), 384).firstOrNull()
            else -> BitmapLoader.thumbnail(file)
        } ?: return null
        val (rel, out) = store.newFile(StoreDir.THUMBNAILS, "jpg")
        BitmapLoader.saveJpeg(bmp, out, 80)
        rel
    }.getOrNull()

    /** 将系统选择器返回的 Uri 完整拷贝至应用私有存储并建档；绝不持久化临时 content:// Uri。 */
    suspend fun importFromPicker(uri: Uri): LumaResult<MediaAsset> = runLuma {
        val imported = store.importUri(uri)
        val kind = when {
            imported.mimeType.startsWith("video/") -> MediaKind.VIDEO
            imported.mimeType == "image/gif" -> MediaKind.GIF
            else -> MediaKind.IMAGE
        }
        val asset = register(imported.relativePath, kind, OriginKind.PICKER, imported.mimeType)
        sets.createForOriginal(asset.id)
        dao.get(asset.id)!!
    }

    /** 丢弃未被任何创作任务引用的临时资产记录及磁盘文件（用于失败或取消任务的回滚）。 */
    suspend fun discard(assets: List<MediaAsset>) = withContext(Dispatchers.IO) {
        if (assets.isEmpty()) return@withContext
        val removed = dao.deleteUnlinked(assets.map { it.id }).toSet()
        assets.filter { it.id in removed }.forEach {
            store.delete(it.storagePath)
            store.delete(it.thumbnailPath)
        }
    }

    /** 清理没有任何数据库记录引用的孤立文件（例如删除中断遗留）；跳过 1 小时内新建的文件以免误删。 */
    suspend fun cleanOrphanFiles(extraKnown: Set<String> = emptySet()) = withContext(Dispatchers.IO) {
        val known = dao.knownPaths()
        OrphanFiles.select(store.storedFiles(minAgeMs = 3_600_000), known, extraKnown).forEach(store::delete)
    }
}
