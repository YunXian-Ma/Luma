package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toAlbum
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.album.Album
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.album.RecentWindow
import com.luma.core.model.media.MediaAsset
import kotlinx.coroutines.flow.Flow

class AlbumDao(private val db: LumaDatabase) {
    /** All, Recent, then the user albums in their display order, each with its set count and up to three newest covers. */
    fun observeSummaries(): Flow<List<AlbumSummary>> = db.observe { c ->
        val cutoff = RecentWindow.cutoff(System.currentTimeMillis())
        val all = c.summary(AlbumRef.All, null, "", "")
        val recent = c.summary(AlbumRef.Recent, null, "", "WHERE s.last_activity_at >= ?", listOf(cutoff))
        val users = c.query("SELECT album_id, name FROM album WHERE album_origin = 1 ORDER BY sort_order, album_id") {
            it.getLong(0) to it.getText(1)
        }.map { (id, name) ->
            c.summary(AlbumRef.User(id), name, "JOIN album_photo_set m ON m.photo_set_id = s.photo_set_id", "WHERE m.album_id = ?", listOf(id))
        }
        listOf(all, recent) + users
    }

    /**
     * Files every set in [setIds] into the user album [albumId] (leaving whatever album it was in);
     * a null [albumId] takes the sets out of their album. A missing target album or set is skipped.
     */
    suspend fun moveSets(setIds: Set<Long>, albumId: Long?) = db.write { c ->
        val target = albumId?.takeIf {
            c.scalarLong("SELECT COUNT(*) FROM album WHERE album_id = ? AND album_origin = 1", listOf(it)) > 0
        }
        if (albumId != null && target == null) return@write
        setIds.forEach { id ->
            c.run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(id))
            if (target != null) {
                c.run(
                    """INSERT INTO album_photo_set (album_id, photo_set_id, added_at)
                       SELECT ?, ?, $NOW_SQL WHERE EXISTS (SELECT 1 FROM photo_set WHERE photo_set_id = ?)""",
                    listOf(target, id, id),
                )
            }
        }
    }

    private fun SQLiteConnection.summary(ref: AlbumRef, name: String?, join: String, where: String, args: List<Any?> = emptyList()): AlbumSummary {
        val count = scalarLong("SELECT COUNT(*) FROM photo_set s $join $where", args).toInt()
        val covers: List<MediaAsset> = query(
            "SELECT ${aliased(MEDIA_COLS, "m")} FROM photo_set s $join " +
                "JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id $where " +
                "ORDER BY s.last_activity_at DESC, s.photo_set_id DESC LIMIT 3",
            args,
        ) { it.toMedia() }
        return AlbumSummary(ref, name, count, covers)
    }
    /** Official albums first (in seed order), then user albums; each with its set count. */
    fun observeAlbums(): Flow<List<Album>> = db.observe { c ->
        c.query(
            """SELECT a.album_id, a.album_key, a.album_origin, a.name, a.sort_order,
                 (SELECT COUNT(*) FROM album_photo_set m WHERE m.album_id = a.album_id)
               FROM album a ORDER BY a.album_origin, a.sort_order, a.album_id""",
        ) { it.toAlbum() }
    }

    suspend fun insertUser(name: String): Long = db.write { c ->
        val order = c.scalarLong("SELECT COALESCE(MAX(sort_order), 0) + 10 FROM album WHERE album_origin = 1")
        c.insert("INSERT INTO album (album_origin, name, sort_order) VALUES (1, ?, ?)", listOf(name, order))
    }

    suspend fun rename(albumId: Long, name: String) = db.write { c ->
        c.run("UPDATE album SET name = ? WHERE album_id = ? AND album_origin = 1", listOf(name, albumId))
    }

    /** Removes a user album and its memberships; the sets themselves stay. Official albums are kept. */
    suspend fun deleteUser(albumId: Long) = db.write { c ->
        c.run(
            "DELETE FROM album_photo_set WHERE album_id IN (SELECT album_id FROM album WHERE album_id = ? AND album_origin = 1)",
            listOf(albumId),
        )
        c.run("DELETE FROM album WHERE album_id = ? AND album_origin = 1", listOf(albumId))
    }

    suspend fun addSet(albumId: Long, setId: Long) = db.write { c ->
        c.run(
            "INSERT OR IGNORE INTO album_photo_set (album_id, photo_set_id, added_at) VALUES (?, ?, $NOW_SQL)",
            listOf(albumId, setId),
        )
    }

    suspend fun removeSet(albumId: Long, setId: Long) = db.write { c ->
        c.run("DELETE FROM album_photo_set WHERE album_id = ? AND photo_set_id = ?", listOf(albumId, setId))
    }
}
