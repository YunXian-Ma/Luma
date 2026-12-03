package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraLabel
import com.luma.core.model.camera.CameraProfile

internal const val CAMERA_PROFILE_COLS =
    "camera_profile_id, profile_key, profile_origin, camera_kind, name, description, base_camera_profile_id, prompt, config_json, sort_order, is_enabled, is_unlocked, preview_ref, labels_json"

internal fun SQLiteStatement.toCameraProfile() = CameraProfile(
    id = getLong(0), key = getText(1), isUserCreated = getLong(2) == 1L,
    kind = CameraKind.from(getLong(3).toInt()), name = getText(4), description = textOrNull(5),
    baseProfileId = longOrNull(6), prompt = textOrNull(7), configJson = getText(8),
    sortOrder = getLong(9).toInt(), isEnabled = getLong(10) == 1L, isUnlocked = getLong(11) == 1L,
    previewRef = textOrNull(12), labels = CameraLabel.parseAll(textOrNull(13)),
)
