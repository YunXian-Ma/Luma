package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.model.photoset.PhotoSet

internal const val PHOTO_SET_COLS = "photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at"

internal fun SQLiteStatement.toPhotoSet() = PhotoSet(
    id = getLong(0), rootAssetId = longOrNull(1), coverAssetId = longOrNull(2),
    lastActivityAt = getLong(3), createdAt = getLong(4),
)
