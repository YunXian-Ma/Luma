package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.NewMediaAsset

class MediaAssetDao(private val db: LumaDatabase) {
    suspend fun insert(a: NewMediaAsset): Long = db.write { c ->
        c.insert(
            """INSERT INTO media_asset (media_kind, origin_kind, storage_path, thumbnail_path, mime_type,
               width_px, height_px, duration_ms, file_size_bytes, captured_at) VALUES (?,?,?,?,?,?,?,?,?,?)""",
            listOf(a.kind.code, a.origin.code, a.storagePath, a.thumbnailPath, a.mimeType, a.widthPx, a.heightPx, a.durationMs, a.fileSizeBytes, a.capturedAt),
        )
    }

    suspend fun get(id: Long): MediaAsset? = db.read { c ->
        c.queryOne("SELECT $MEDIA_COLS FROM media_asset WHERE media_asset_id = ?", listOf(id)) { it.toMedia() }
    }

    suspend fun setThumbnail(id: Long, path: String) = db.write { c ->
        c.run("UPDATE media_asset SET thumbnail_path = ? WHERE media_asset_id = ?", listOf(path, id))
    }
}
