package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.intOrNull
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind

internal const val MEDIA_COLS =
    "media_asset_id, media_kind, origin_kind, storage_path, thumbnail_path, mime_type, width_px, height_px, duration_ms, file_size_bytes, captured_at, created_at, photo_set_id"

internal fun SQLiteStatement.toMedia(o: Int = 0) = MediaAsset(
    id = getLong(o),
    kind = MediaKind.from(getLong(o + 1).toInt()),
    origin = OriginKind.from(getLong(o + 2).toInt()),
    storagePath = getText(o + 3),
    thumbnailPath = textOrNull(o + 4),
    mimeType = getText(o + 5),
    widthPx = intOrNull(o + 6),
    heightPx = intOrNull(o + 7),
    durationMs = longOrNull(o + 8),
    fileSizeBytes = longOrNull(o + 9),
    capturedAt = longOrNull(o + 10),
    createdAt = getLong(o + 11),
    photoSetId = longOrNull(o + 12),
)
