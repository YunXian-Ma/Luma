package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.toAlbum
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.album.Album
import kotlinx.coroutines.flow.Flow

class AlbumDao(private val db: LumaDatabase) {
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
