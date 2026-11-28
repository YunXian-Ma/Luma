package com.luma.core.data.repository

import android.net.Uri
import com.luma.core.common.LumaResult
import com.luma.core.common.runLuma
import com.luma.core.database.dao.MediaAssetDao
import com.luma.core.image.BitmapLoader
import com.luma.core.media.VideoFrames
import com.luma.core.model.media.AssetWithWorkCount
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.NewMediaAsset
import com.luma.core.model.media.OriginKind
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import com.luma.core.common.LumaError
import com.luma.core.common.ensure

class MediaRepository(
    private val dao: MediaAssetDao,
    private val store: LumaFileStore,
) {
    fun observeRecentOriginals(limit: Int = 60): Flow<List<AssetWithWorkCount>> = dao.observeRecentOriginals(limit)
    fun observeByKinds(vararg kinds: MediaKind): Flow<List<MediaAsset>> = dao.observeByKinds(kinds.toList())
    suspend fun get(id: Long): MediaAsset? = dao.get(id)
    fun file(path: String): File = store.resolve(path)
    fun file(asset: MediaAsset): File = store.resolve(asset.storagePath)

    /** Registers a file already inside app storage (camera capture or generated output). */
    suspend fun register(
        relativePath: String,
        kind: MediaKind,
        origin: OriginKind,
        mime: String,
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
            ),
        )
        dao.get(id)!!
    }

    private fun makeThumbnail(file: File, kind: MediaKind): String? = runCatching {
        val bmp = when (kind) {
            MediaKind.VIDEO -> VideoFrames.extract(file, listOf(0L), 384).firstOrNull()
            else -> BitmapLoader.thumbnail(file)
        } ?: return null
        val (rel, out) = store.newFile(StoreDir.THUMBNAILS, "jpg")
        BitmapLoader.saveJpeg(bmp, out, 80)
        rel
    }.getOrNull()

    /** Copies a system-picker Uri into app-private storage and records it. Never keeps the content:// Uri. */
    suspend fun importFromPicker(uri: Uri): LumaResult<MediaAsset> = runLuma {
        val imported = store.importUri(uri)
        val kind = when {
            imported.mimeType.startsWith("video/") -> MediaKind.VIDEO
            imported.mimeType == "image/gif" -> MediaKind.GIF
            else -> MediaKind.IMAGE
        }
        register(imported.relativePath, kind, OriginKind.PICKER, imported.mimeType)
    }

    /** Deletion is refused while any creative work still references the asset. */
    suspend fun delete(asset: MediaAsset): LumaResult<Unit> = runLuma {
        ensure(dao.referenceCount(asset.id) == 0, LumaError.ASSET_IN_USE)
        dao.delete(asset.id)
        store.delete(asset.storagePath)
        store.delete(asset.thumbnailPath)
    }
}
