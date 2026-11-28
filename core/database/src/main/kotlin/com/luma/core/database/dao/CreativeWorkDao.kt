package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CREATIVE_WORK_COLS
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toCreativeWork
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.AssetRole
import com.luma.core.model.work.CreativeWork
import com.luma.core.model.work.GalleryBadge
import com.luma.core.model.work.NewWork
import com.luma.core.model.work.WorkWithAssets
import kotlinx.coroutines.flow.Flow

class CreativeWorkDao(private val db: LumaDatabase) {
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
        c.queryOne("SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE creative_work_id = ?", listOf(id)) { it.toCreativeWork() }?.let { withAssets(c, it) }
    }

    fun observe(id: Long): Flow<WorkWithAssets?> = db.observe { c ->
        c.queryOne("SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE creative_work_id = ?", listOf(id)) { it.toCreativeWork() }?.let { withAssets(c, it) }
    }

    fun observeAll(): Flow<List<WorkWithAssets>> = db.observe { c ->
        c.query("SELECT $CREATIVE_WORK_COLS FROM creative_work ORDER BY created_at DESC, creative_work_id DESC") { it.toCreativeWork() }
            .map { withAssets(c, it) }
    }

    /** Works derived from one original, newest first. */
    fun observeForOriginal(assetId: Long): Flow<List<WorkWithAssets>> = db.observe { c ->
        c.query(
            """SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE creative_work_id IN
               (SELECT creative_work_id FROM creative_work_asset WHERE media_asset_id = ? AND asset_role = 1)
               ORDER BY created_at DESC, creative_work_id DESC""",
            listOf(assetId),
        ) { it.toCreativeWork() }.map { withAssets(c, it) }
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
