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

/** 媒体资产表（`media_asset`）的数据访问对象（DAO）。 */
class MediaAssetDao(private val db: LumaDatabase) {
    /** 插入一条媒体资产记录并返回自增主键 ID。 */
    suspend fun insert(a: NewMediaAsset): Long = db.write { c ->
        c.insert(
            """INSERT INTO media_asset (media_kind, origin_kind, storage_path, thumbnail_path, mime_type,
               width_px, height_px, duration_ms, file_size_bytes, captured_at, photo_set_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
            listOf(a.kind.code, a.origin.code, a.storagePath, a.thumbnailPath, a.mimeType, a.widthPx, a.heightPx, a.durationMs, a.fileSizeBytes, a.capturedAt, a.photoSetId),
        )
    }

    /** 按主键查询单个媒体资产，不存在则返回 null。 */
    suspend fun get(id: Long): MediaAsset? = db.read { c ->
        c.queryOne("SELECT $MEDIA_COLS FROM media_asset WHERE media_asset_id = ?", listOf(id)) { it.toMedia() }
    }

    /** 按时间倒序观察所有原始照片（相机拍摄或相册导入，且作为照片集原图）。 */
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

    /** 每个照片集取最新的一张静态图片（不区分拍摄、导入或生成来源），按时间倒序组成瞬间时间线。 */
    fun observeMomentPhotos(): Flow<List<PhotoTimelineEntry>> = db.observe { c ->
        val assetCols = "m.${MEDIA_COLS.replace(", ", ", m.")}"
        // 对每个 photo_set 子查询最新一张 IMAGE 记录，再按拍摄/创建时间倒序排列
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

    /** 更新指定媒体资产的缩略图路径。 */
    suspend fun setThumbnail(id: Long, path: String) = db.write { c ->
        c.run("UPDATE media_asset SET thumbnail_path = ? WHERE media_asset_id = ?", listOf(path, id))
    }

    /**
     * 在 [ids] 中删除没有任何任务关联的记录（例如任务在完成前失败所产生的临时输出），
     * 并返回实际被删除的 ID 列表。
     */
    suspend fun deleteUnlinked(ids: List<Long>): List<Long> = db.write { c ->
        ids.filter { id ->
            val linked = c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(id)) > 0
            if (!linked) c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(id))
            !linked
        }
    }

    /** 返回媒体库当前仍引用的全部文件路径集合（包括原图、输出图和缩略图）。 */
    suspend fun knownPaths(): Set<String> = db.read { c ->
        c.query("SELECT storage_path, thumbnail_path FROM media_asset") { listOfNotNull(it.getText(0), it.textOrNull(1)) }
            .flatten().toSet()
    }
}