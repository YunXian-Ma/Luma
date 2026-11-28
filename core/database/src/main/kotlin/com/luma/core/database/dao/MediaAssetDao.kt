package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.media.AssetWithWorkCount
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.NewMediaAsset
import kotlinx.coroutines.flow.Flow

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

    suspend fun getAll(ids: List<Long>): List<MediaAsset> = ids.mapNotNull { get(it) }

    /** Originals (camera or imported) with the number of works that used them as input. */
    fun observeRecentOriginals(limit: Int): Flow<List<AssetWithWorkCount>> = db.observe { c ->
        c.query(
            """SELECT $MEDIA_COLS,
                 (SELECT COUNT(DISTINCT w.creative_work_id) FROM creative_work_asset w
                   WHERE w.media_asset_id = media_asset.media_asset_id AND w.asset_role = 1)
               FROM media_asset WHERE origin_kind IN (0, 1)
               ORDER BY created_at DESC, media_asset_id DESC LIMIT ?""",
            listOf(limit),
        ) { AssetWithWorkCount(it.toMedia(), it.getLong(12).toInt()) }
    }

    /** Every library asset of the given kinds (originals and generated), newest first. */
    fun observeByKinds(kinds: List<MediaKind>): Flow<List<MediaAsset>> = db.observe { c ->
        val marks = kinds.joinToString(",") { "?" }
        c.query(
            "SELECT $MEDIA_COLS FROM media_asset WHERE media_kind IN ($marks) ORDER BY created_at DESC, media_asset_id DESC",
            kinds.map { it.code },
        ) { it.toMedia() }
    }

    suspend fun setThumbnail(id: Long, path: String) = db.write { c ->
        c.run("UPDATE media_asset SET thumbnail_path = ? WHERE media_asset_id = ?", listOf(path, id))
    }

    suspend fun referenceCount(id: Long): Int = db.read { c ->
        c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(id)).toInt()
    }

    suspend fun delete(id: Long) = db.write { c ->
        c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(id))
    }
}
