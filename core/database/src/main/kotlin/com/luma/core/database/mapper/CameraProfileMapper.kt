package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraLabel
import com.luma.core.model.camera.CameraProfile

/** `camera_profile` 表查询列清单（与 [toCameraProfile] 索引顺序严格对应）。 */
internal const val CAMERA_PROFILE_COLS =
    "camera_profile_id, profile_key, profile_origin, camera_kind, name, description, prompt, config_json, sort_order, is_enabled, is_unlocked, preview_ref, labels_json, category_id"

/** 将当前 SQLite 结果行映射为 [CameraProfile] 领域模型。 */
internal fun SQLiteStatement.toCameraProfile() = CameraProfile(
    id = getLong(0), key = getText(1), isUserCreated = getLong(2) == 1L,
    kind = CameraKind.from(getLong(3).toInt()), name = getText(4), description = textOrNull(5),
    prompt = textOrNull(6), configJson = getText(7),
    sortOrder = getLong(8).toInt(), isEnabled = getLong(9) == 1L, isUnlocked = getLong(10) == 1L,
    previewRef = textOrNull(11), labels = CameraLabel.parseAll(textOrNull(12)),
    categoryId = longOrNull(13),
)

/** `camera_category` 表查询列清单（与 [toCameraCategory] 索引顺序严格对应）。 */
internal const val CAMERA_CATEGORY_COLS =
    "camera_category_id, category_key, sort_order, labels_json"

/** 将当前 SQLite 结果行映射为 [CameraCategory] 领域模型。 */
internal fun SQLiteStatement.toCameraCategory() = CameraCategory(
    id = getLong(0),
    key = getText(1),
    sortOrder = getLong(2).toInt(),
    labels = CameraLabel.parseAll(textOrNull(3)),
)
