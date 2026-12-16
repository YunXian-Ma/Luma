package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.camera.AssetKind
import com.luma.core.model.camera.CameraAsset

/** `camera_asset` 表查询列清单（与 [toCameraAsset] 索引顺序严格对应）。 */
internal const val CAMERA_ASSET_COLS =
    "camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key, created_at"

/** 将当前 SQLite 结果行映射为 [CameraAsset] 领域模型。 */
internal fun SQLiteStatement.toCameraAsset() = CameraAsset(
    id = getLong(0),
    cameraProfileId = longOrNull(1),
    draftKey = textOrNull(2),
    kind = AssetKind.from(getLong(3).toInt()),
    storagePath = getText(4),
    width = getLong(5).toInt(),
    height = getLong(6).toInt(),
    description = getText(7),
    adapterKey = getText(8),
    createdAt = getLong(9),
)
