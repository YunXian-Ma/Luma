package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.album.Album

/** Columns: album_id, album_key, album_origin, name, sort_order, set count. */
internal fun SQLiteStatement.toAlbum() = Album(
    id = getLong(0), key = textOrNull(1), isOfficial = getLong(2) == 0L, name = textOrNull(3),
    sortOrder = getLong(4).toInt(), setCount = getLong(5).toInt(),
)
