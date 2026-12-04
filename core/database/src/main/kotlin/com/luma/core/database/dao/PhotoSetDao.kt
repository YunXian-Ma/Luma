package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.PHOTO_SET_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.mapper.toPhotoSet
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.RecentWindow
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.Moment
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.Flow

class PhotoSetDao(private val db: LumaDatabase) {
    fun observeItems(setId: Long): Flow<List<PhotoSetItem>> = db.observe { it.setItems(setId) }

    fun observeMoments(): Flow<List<Moment>> = db.observe { c ->
        c.query(
            """SELECT s.photo_set_id, COALESCE(latest.captured_at, latest.created_at, s.created_at),
                      COALESCE(latest.thumbnail_path, latest.storage_path)
               FROM photo_set s
               LEFT JOIN media_asset latest ON latest.media_asset_id = (
                 SELECT newest.media_asset_id FROM media_asset newest
                 WHERE newest.photo_set_id = s.photo_set_id AND newest.media_kind = 1
                 ORDER BY COALESCE(newest.captured_at, newest.created_at) DESC, newest.media_asset_id DESC
                 LIMIT 1
               )""",
        ) { Moment(it.getLong(0), it.getLong(1), it.textOrNull(2)) }
    }

    /** Sets of [ref], newest activity first, each marked with the album it is filed in. */
    fun observeSummaries(ref: AlbumRef): Flow<List<PhotoSetSummary>> = db.observe { c ->
        val cols = aliased(PHOTO_SET_COLS, "s")
        val order = "ORDER BY s.last_activity_at DESC, s.photo_set_id DESC"
        val sets = when (ref) {
            AlbumRef.All -> c.query("SELECT $cols FROM photo_set s $order") { it.toPhotoSet() }
            AlbumRef.Recent -> c.query(
                "SELECT $cols FROM photo_set s WHERE s.last_activity_at >= ? $order",
                listOf(RecentWindow.cutoff(System.currentTimeMillis())),
            ) { it.toPhotoSet() }
            is AlbumRef.User -> c.query(
                "SELECT $cols FROM photo_set s JOIN album_photo_set m ON m.photo_set_id = s.photo_set_id WHERE m.album_id = ? $order",
                listOf(ref.id),
            ) { it.toPhotoSet() }
        }
        val albumOf = c.query("SELECT photo_set_id, album_id FROM album_photo_set") { it.getLong(0) to it.getLong(1) }.toMap()
        sets.map { PhotoSetItems.summarize(it, c.setItems(it.id)).copy(albumId = albumOf[it.id]) }
    }

    /** Cover asset of each given set, newest activity first; sets without a cover are skipped. */
    suspend fun coverAssets(ids: Set<Long>): List<MediaAsset> {
        if (ids.isEmpty()) return emptyList()
        val marks = ids.joinToString(",") { "?" }
        return db.read { c ->
            c.query(
                "SELECT ${aliased(MEDIA_COLS, "m")} FROM photo_set s JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id " +
                    "WHERE s.photo_set_id IN ($marks) ORDER BY s.last_activity_at DESC, s.photo_set_id DESC",
                ids.toList(),
            ) { it.toMedia() }
        }
    }

    /** Starts a set rooted at a freshly saved original. */
    suspend fun createForOriginal(assetId: Long): Long = db.write { c ->
        val id = c.insert("INSERT INTO photo_set (root_media_asset_id, cover_media_asset_id) VALUES (?, ?)", listOf(assetId, assetId))
        c.run("UPDATE media_asset SET photo_set_id = ? WHERE media_asset_id = ?", listOf(id, assetId))
        id
    }

    /** Deletes only the original; works made from it stay in the set. Returns the asset whose file must go. */
    suspend fun deleteOriginal(setId: Long): MediaAsset? = db.write { c ->
        val rootId = c.rootOf(setId) ?: return@write null
        val asset = c.mediaById(rootId)
        c.run("DELETE FROM creative_work_asset WHERE media_asset_id = ?", listOf(rootId))
        c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(rootId))
        c.run("UPDATE photo_set SET root_media_asset_id = NULL WHERE photo_set_id = ?", listOf(setId))
        c.refreshSet(setId)
        asset
    }

    /** Deletes the whole set (original, works, outputs, album links). Returns the assets whose files must go. */
    suspend fun deleteSet(setId: Long): List<MediaAsset> = db.write { c ->
        val assets = c.query("SELECT $MEDIA_COLS FROM media_asset WHERE photo_set_id = ?", listOf(setId)) { it.toMedia() }
        c.run(
            "DELETE FROM creative_work_asset WHERE creative_work_id IN (SELECT creative_work_id FROM creative_work WHERE photo_set_id = ?)",
            listOf(setId),
        )
        c.run(
            "DELETE FROM creative_work_asset WHERE media_asset_id IN (SELECT media_asset_id FROM media_asset WHERE photo_set_id = ?)",
            listOf(setId),
        )
        c.run("DELETE FROM creative_work WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM media_asset WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM photo_set WHERE photo_set_id = ?", listOf(setId))
        assets
    }
}
