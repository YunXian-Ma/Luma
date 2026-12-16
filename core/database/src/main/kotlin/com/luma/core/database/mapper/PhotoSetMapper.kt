package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.model.photoset.PhotoSet

/** `photo_set` 表查询列清单（与 [toPhotoSet] 索引顺序严格对应）。 */
internal const val PHOTO_SET_COLS = "photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at"

/** 将当前 SQLite 结果行映射为 [PhotoSet] 领域模型。 */
internal fun SQLiteStatement.toPhotoSet() = PhotoSet(
    id = getLong(0), rootAssetId = longOrNull(1), coverAssetId = longOrNull(2),
    lastActivityAt = getLong(3), createdAt = getLong(4),
)
