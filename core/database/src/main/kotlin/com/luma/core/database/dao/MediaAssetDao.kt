package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.NewMediaAsset
import com.luma.core.model.media.OriginKind
import com.luma.core.model.photoset.PhotoTimelineEntry
import kotlinx.coroutines.flow.Flow

class MediaAssetDao(private val db: LumaDatabase) {
    suspend fun insert(a: NewMediaAsset): Long = db.write { c ->
        c.insert(
            """INSERT INTO media_asset (media_kind, origin_kind, storage_path, thumbnail_path, mime_type,
               width_px, height_px, duration_ms, file_size_bytes, captured_at, photo_set_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
            listOf(a.kind.code, a.origin.code, a.storagePath, a.thumbnailPath, a.mimeType, a.widthPx, a.heightPx, a.durationMs, a.fileSizeBytes, a.capturedAt, a.photoSetId),
        )
    }

    suspend fun get(id: Long): MediaAsset? = db.read { c ->
        c.queryOne("SELECT $MEDIA_COLS FROM media_asset WHERE media_asset_id = ?", listOf(id)) { it.toMedia() }
    }

    fun observeOriginalPhotos(): Flow<List<PhotoTimelineEntry>> = db.observe { c ->
        val assetCols = "m.${MEDIA_COLS.replace(", ", ", m.")}"
        c.query(
            """SELECT $assetCols, s.photo_set_id, COALESCE(m.captured_at, m.created_at)
               FROM media_asset m
               JOIN photo_set s ON s.root_media_asset_id = m.media_asset_id
               WHERE m.media_kind = ? AND m.origin_kind IN (?, ?)
               ORDER BY COALESCE(m.captured_at, m.created_at) DESC, m.media_asset_id DESC""",
            listOf(MediaKind.IMAGE.code, OriginKind.CAMERA.code, OriginKind.PICKER.code),
        ) { row ->
            PhotoTimelineEntry(row.toMedia(), row.getLong(13), row.getLong(14))
        }
    }

    /** One newest still image per photo set, regardless of camera/import/generated origin. */
    /** One newest still image per photo set, regardless of camera/import/generated origin. */
    fun observeMomentPhotos(): Flow<List<PhotoTimelineEntry>> = db.observe { c ->
        val assetCols = "m.${MEDIA_COLS.replace(", ", ", m.")}"
        c.query(
            """SELECT $assetCols, s.photo_set_id, COALESCE(m.captured_at, m.created_at)
               FROM photo_set s
               JOIN media_asset m ON m.media_asset_id = (
                 SELECT newest.media_asset_id FROM media_asset newest
                 WHERE newest.photo_set_id = s.photo_set_id AND newest.media_kind = ?
                 ORDER BY COALESCE(newest.captured_at, newest.created_at) DESC, newest.media_asset_id DESC
                 LIMIT 1
               )
               ORDER BY COALESCE(m.captured_at, m.created_at) DESC, m.media_asset_id DESC""",
            listOf(MediaKind.IMAGE.code),
        ) { row ->
            PhotoTimelineEntry(row.toMedia(), row.getLong(13), row.getLong(14))
        }
    }

    suspend fun setThumbnail(id: Long, path: String) = db.write { c ->
        c.run("UPDATE media_asset SET thumbnail_path = ? WHERE media_asset_id = ?", listOf(path, id))
    }

    /**
     * Removes the records among [ids] that no work links to (e.g. outputs of a work that failed
     * before completing) and returns the ids actually removed.
     */
    suspend fun deleteUnlinked(ids: List<Long>): List<Long> = db.write { c ->
        ids.filter { id ->
            val linked = c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(id)) > 0
            if (!linked) c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(id))
            !linked
        }
    }

    /** Every file path the library still references (originals, outputs, thumbnails). */
    suspend fun knownPaths(): Set<String> = db.read { c ->
        c.query("SELECT storage_path, thumbnail_path FROM media_asset") { listOfNotNull(it.getText(0), it.textOrNull(1)) }
            .flatten().toSet()
    }
}