package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.work.CreativeWork
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus

/** `creative_work` 表查询列清单（与 [toCreativeWork] 索引顺序严格对应）。 */
internal const val CREATIVE_WORK_COLS =
    "creative_work_id, work_kind, status, camera_profile_id, camera_name_snapshot, camera_config_snapshot_json, parameters_json, error_message, attempt_count, created_at, completed_at, viewed_at, photo_set_id"

/** 将当前 SQLite 结果行映射为 [CreativeWork] 领域模型。 */
internal fun SQLiteStatement.toCreativeWork() = CreativeWork(
    id = getLong(0), kind = WorkKind.from(getLong(1).toInt()), status = WorkStatus.from(getLong(2).toInt()),
    cameraProfileId = longOrNull(3), cameraNameSnapshot = textOrNull(4), cameraConfigSnapshotJson = getText(5),
    parametersJson = getText(6), errorMessage = textOrNull(7), attemptCount = getLong(8).toInt(),
    createdAt = getLong(9), completedAt = longOrNull(10), viewedAt = longOrNull(11),
    photoSetId = longOrNull(12),
)
