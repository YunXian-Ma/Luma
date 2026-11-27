package com.luma.core.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.luma.core.model.AssetRole
import com.luma.core.model.AssetWithWorkCount
import com.luma.core.model.CameraKind
import com.luma.core.model.CameraProfile
import com.luma.core.model.CreativeWork
import com.luma.core.model.GalleryBadge
import com.luma.core.model.MediaAsset
import com.luma.core.model.MediaKind
import com.luma.core.model.NewMediaAsset
import com.luma.core.model.OriginKind
import com.luma.core.model.WorkKind
import com.luma.core.model.WorkStatus
import com.luma.core.model.WorkWithAssets
import kotlinx.coroutines.flow.Flow

private const val NOW_SQL = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"

private const val MEDIA_COLS =
    "media_asset_id, media_kind, origin_kind, storage_path, thumbnail_path, mime_type, width_px, height_px, duration_ms, file_size_bytes, captured_at, created_at"

private fun SQLiteStatement.toMedia(o: Int = 0) = MediaAsset(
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
)

class MediaAssetDao(private val db: LumaDatabase) {
    suspend fun insert(a: NewMediaAsset): Long = db.write { c ->
        c.insert(
            """INSERT INTO media_asset (media_kind, origin_kind, storage_path, thumbnail_path, mime_type,
               width_px, height_px, duration_ms, file_size_bytes, captured_at) VALUES (?,?,?,?,?,?,?,?,?,?)""",
            listOf(a.kind.code, a.origin.code, a.storagePath, a.thumbnailPath, a.mimeType, a.widthPx, a.heightPx, a.durationMs, a.fileSizeBytes, a.capturedAt),
        )
    }

    suspend fun get(id: Long): MediaAsset? = db.read { c ->
        c.queryOne("SELECT $MEDIA_COLS FROM media_asset WHERE media_asset_id = ?", listOf(id)) { it.toMedia() }
    }

    suspend fun getAll(ids: List<Long>): List<MediaAsset> = ids.mapNotNull { get(it) }

    /** Originals (camera or imported) with the number of works that used them as input. */
    fun observeRecentOriginals(limit: Int): Flow<List<AssetWithWorkCount>> = db.observe { c ->
        c.query(
            """SELECT $MEDIA_COLS,
                 (SELECT COUNT(DISTINCT w.creative_work_id) FROM creative_work_asset w
                   WHERE w.media_asset_id = media_asset.media_asset_id AND w.asset_role = 1)
               FROM media_asset WHERE origin_kind IN (0, 1)
               ORDER BY created_at DESC, media_asset_id DESC LIMIT ?""",
            listOf(limit),
        ) { AssetWithWorkCount(it.toMedia(), it.getLong(12).toInt()) }
    }

    /** Every library asset of the given kinds (originals and generated), newest first. */
    fun observeByKinds(kinds: List<MediaKind>): Flow<List<MediaAsset>> = db.observe { c ->
        val marks = kinds.joinToString(",") { "?" }
        c.query(
            "SELECT $MEDIA_COLS FROM media_asset WHERE media_kind IN ($marks) ORDER BY created_at DESC, media_asset_id DESC",
            kinds.map { it.code },
        ) { it.toMedia() }
    }

    suspend fun setThumbnail(id: Long, path: String) = db.write { c ->
        c.run("UPDATE media_asset SET thumbnail_path = ? WHERE media_asset_id = ?", listOf(path, id))
    }

    suspend fun referenceCount(id: Long): Int = db.read { c ->
        c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(id)).toInt()
    }

    suspend fun delete(id: Long) = db.write { c ->
        c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(id))
    }
}

class CameraProfileDao(private val db: LumaDatabase) {
    private val cols =
        "camera_profile_id, profile_key, profile_origin, camera_kind, name, description, base_camera_profile_id, prompt, config_json, sort_order, is_enabled"

    private fun SQLiteStatement.toProfile() = CameraProfile(
        id = getLong(0), key = getText(1), isUserCreated = getLong(2) == 1L,
        kind = CameraKind.from(getLong(3).toInt()), name = getText(4), description = textOrNull(5),
        baseProfileId = longOrNull(6), prompt = textOrNull(7), configJson = getText(8),
        sortOrder = getLong(9).toInt(), isEnabled = getLong(10) == 1L,
    )

    /** Enabled cameras in selector order (idx_camera_profile_display). */
    fun observeEnabled(): Flow<List<CameraProfile>> = db.observe { c ->
        c.query(
            "SELECT $cols FROM camera_profile WHERE is_enabled = 1 ORDER BY profile_origin, sort_order, camera_profile_id",
        ) { it.toProfile() }
    }

    suspend fun get(id: Long): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $cols FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.toProfile() }
    }

    suspend fun customCount(): Int = db.read { c ->
        c.scalarLong("SELECT COUNT(*) FROM camera_profile WHERE profile_origin = 1").toInt()
    }

    suspend fun insertCustom(key: String, name: String, description: String?, base: Long, prompt: String?, configJson: String, kind: CameraKind): Long =
        db.write { c ->
            val order = c.scalarLong("SELECT COALESCE(MAX(sort_order), 100) + 10 FROM camera_profile WHERE profile_origin = 1")
            c.insert(
                """INSERT INTO camera_profile (profile_key, profile_origin, camera_kind, name, description,
                   base_camera_profile_id, prompt, config_json, sort_order, is_enabled)
                   VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, 1)""",
                listOf(key, kind.code, name, description, base, prompt, configJson, order),
            )
        }

    suspend fun setEnabled(id: Long, enabled: Boolean) = db.write { c ->
        c.run("UPDATE camera_profile SET is_enabled = ? WHERE camera_profile_id = ?", listOf(enabled, id))
    }

    suspend fun deleteCustom(id: Long) = db.write { c ->
        c.run("DELETE FROM camera_profile WHERE camera_profile_id = ? AND profile_origin = 1", listOf(id))
    }
}

data class NewWork(
    val kind: WorkKind,
    val status: WorkStatus,
    val cameraProfileId: Long?,
    val cameraName: String?,
    val cameraConfigSnapshotJson: String = "{}",
    val parametersJson: String = "{}",
)

class CreativeWorkDao(private val db: LumaDatabase) {
    private val cols =
        "creative_work_id, work_kind, status, camera_profile_id, camera_name_snapshot, camera_config_snapshot_json, parameters_json, error_message, attempt_count, created_at, completed_at, viewed_at"

    private fun SQLiteStatement.toWork() = CreativeWork(
        id = getLong(0), kind = WorkKind.from(getLong(1).toInt()), status = WorkStatus.from(getLong(2).toInt()),
        cameraProfileId = longOrNull(3), cameraNameSnapshot = textOrNull(4), cameraConfigSnapshotJson = getText(5),
        parametersJson = getText(6), errorMessage = textOrNull(7), attemptCount = getLong(8).toInt(),
        createdAt = getLong(9), completedAt = longOrNull(10), viewedAt = longOrNull(11),
    )

    private fun assetsOf(c: SQLiteConnection, workId: Long, role: AssetRole): List<MediaAsset> =
        c.query(
            """SELECT ${MEDIA_COLS.split(", ").joinToString(", ") { "m.$it" }}
               FROM creative_work_asset l JOIN media_asset m ON m.media_asset_id = l.media_asset_id
               WHERE l.creative_work_id = ? AND l.asset_role = ? ORDER BY l.position""",
            listOf(workId, role.code),
        ) { it.toMedia() }

    private fun withAssets(c: SQLiteConnection, w: CreativeWork) =
        WorkWithAssets(w, assetsOf(c, w.id, AssetRole.INPUT), assetsOf(c, w.id, AssetRole.OUTPUT))

    suspend fun insert(w: NewWork, inputs: List<Long>): Long = db.write { c ->
        val id = c.insert(
            """INSERT INTO creative_work (work_kind, status, camera_profile_id, camera_name_snapshot,
               camera_config_snapshot_json, parameters_json) VALUES (?,?,?,?,?,?)""",
            listOf(w.kind.code, w.status.code, w.cameraProfileId, w.cameraName, w.cameraConfigSnapshotJson, w.parametersJson),
        )
        inputs.forEachIndexed { i, a -> link(c, id, a, AssetRole.INPUT, i) }
        id
    }

    private fun link(c: SQLiteConnection, workId: Long, assetId: Long, role: AssetRole, pos: Int) {
        c.run(
            "INSERT INTO creative_work_asset (creative_work_id, media_asset_id, asset_role, position) VALUES (?,?,?,?)",
            listOf(workId, assetId, role.code, pos),
        )
    }

    /** Replaces the outputs of a work and marks it completed in one transaction. */
    suspend fun complete(workId: Long, outputs: List<Long>) = db.write { c ->
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ? AND asset_role = ?", listOf(workId, AssetRole.OUTPUT.code))
        outputs.forEachIndexed { i, a -> link(c, workId, a, AssetRole.OUTPUT, i) }
        c.run(
            "UPDATE creative_work SET status = 2, error_message = NULL, completed_at = $NOW_SQL WHERE creative_work_id = ?",
            listOf(workId),
        )
    }

    suspend fun markProcessing(workId: Long, retry: Boolean) = db.write { c ->
        c.run(
            "UPDATE creative_work SET status = 1, error_message = NULL, attempt_count = attempt_count + ? WHERE creative_work_id = ?",
            listOf(if (retry) 1 else 0, workId),
        )
    }

    suspend fun markFailed(workId: Long, message: String) = db.write { c ->
        c.run("UPDATE creative_work SET status = 3, error_message = ? WHERE creative_work_id = ?", listOf(message, workId))
    }

    suspend fun markViewed(workId: Long) = db.write { c ->
        c.run("UPDATE creative_work SET viewed_at = $NOW_SQL WHERE creative_work_id = ? AND viewed_at IS NULL", listOf(workId))
    }

    suspend fun updateParameters(workId: Long, json: String) = db.write { c ->
        c.run("UPDATE creative_work SET parameters_json = ? WHERE creative_work_id = ?", listOf(json, workId))
    }

    suspend fun get(id: Long): WorkWithAssets? = db.read { c ->
        c.queryOne("SELECT $cols FROM creative_work WHERE creative_work_id = ?", listOf(id)) { it.toWork() }?.let { withAssets(c, it) }
    }

    fun observe(id: Long): Flow<WorkWithAssets?> = db.observe { c ->
        c.queryOne("SELECT $cols FROM creative_work WHERE creative_work_id = ?", listOf(id)) { it.toWork() }?.let { withAssets(c, it) }
    }

    fun observeAll(): Flow<List<WorkWithAssets>> = db.observe { c ->
        c.query("SELECT $cols FROM creative_work ORDER BY created_at DESC, creative_work_id DESC") { it.toWork() }
            .map { withAssets(c, it) }
    }

    /** Works derived from one original, newest first. */
    fun observeForOriginal(assetId: Long): Flow<List<WorkWithAssets>> = db.observe { c ->
        c.query(
            """SELECT $cols FROM creative_work WHERE creative_work_id IN
               (SELECT creative_work_id FROM creative_work_asset WHERE media_asset_id = ? AND asset_role = 1)
               ORDER BY created_at DESC, creative_work_id DESC""",
            listOf(assetId),
        ) { it.toWork() }.map { withAssets(c, it) }
    }

    fun observeBadge(): Flow<GalleryBadge> = db.observe { c ->
        GalleryBadge(
            processing = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 1").toInt(),
            unseen = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 2 AND viewed_at IS NULL").toInt(),
        )
    }

    /** Works left in "processing" by a killed process; WorkManager re-queues or fails them. */
    suspend fun processingIds(): List<Long> = db.read { c ->
        c.query("SELECT creative_work_id FROM creative_work WHERE status = 1") { it.getLong(0) }
    }

    /**
     * Deletes a work and its links. Returns the output assets that no other work references
     * any more, so the caller can remove their files.
     */
    suspend fun delete(workId: Long): List<MediaAsset> = db.write { c ->
        val outputs = assetsOf(c, workId, AssetRole.OUTPUT)
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ?", listOf(workId))
        c.run("DELETE FROM creative_work WHERE creative_work_id = ?", listOf(workId))
        outputs.filter {
            c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(it.id)) == 0L
        }
    }
}
