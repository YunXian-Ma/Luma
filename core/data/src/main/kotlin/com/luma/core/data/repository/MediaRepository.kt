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

class MediaRepository(
    private val dao: MediaAssetDao,
    private val store: LumaFileStore,
    private val sets: PhotoSetDao,
) {
    suspend fun get(id: Long): MediaAsset? = dao.get(id)
    fun observeOriginalPhotos(): Flow<List<PhotoTimelineEntry>> = dao.observeOriginalPhotos()
    fun observeMomentPhotos(): Flow<List<PhotoTimelineEntry>> = dao.observeMomentPhotos()
    fun file(path: String): File = store.resolve(path)
    fun file(asset: MediaAsset): File = store.resolve(asset.storagePath)

    /** Registers a file already inside app storage (camera capture or generated output). */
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
        val asset = register(imported.relativePath, kind, OriginKind.PICKER, imported.mimeType)
        sets.createForOriginal(asset.id)
        dao.get(asset.id)!!
    }

    /** Drops records and files of [assets] that no work links to (outputs of a work that did not complete). */
    suspend fun discard(assets: List<MediaAsset>) = withContext(Dispatchers.IO) {
        if (assets.isEmpty()) return@withContext
        val removed = dao.deleteUnlinked(assets.map { it.id }).toSet()
        assets.filter { it.id in removed }.forEach {
            store.delete(it.storagePath)
            store.delete(it.thumbnailPath)
        }
    }

    /** Deletes files no record points to (e.g. left over when a delete was interrupted). Recent files are skipped. */
    suspend fun cleanOrphanFiles(extraKnown: Set<String> = emptySet()) = withContext(Dispatchers.IO) {
        val known = dao.knownPaths()
        OrphanFiles.select(store.storedFiles(minAgeMs = 3_600_000), known, extraKnown).forEach(store::delete)
    }
}
