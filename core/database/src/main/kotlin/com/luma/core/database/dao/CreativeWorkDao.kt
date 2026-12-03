package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.LumaDatabase
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.AssetRole
import com.luma.core.model.work.GalleryBadge
import com.luma.core.model.work.StudioStats
import com.luma.core.model.work.NewWork
import com.luma.core.model.work.WorkWithAssets
import kotlinx.coroutines.flow.Flow

class CreativeWorkDao(private val db: LumaDatabase) {
    suspend fun insert(w: NewWork, inputs: List<Long>): Long = db.write { c ->
        val id = c.insert(
            """INSERT INTO creative_work (work_kind, status, camera_profile_id, camera_name_snapshot,
               camera_config_snapshot_json, parameters_json, photo_set_id) VALUES (?,?,?,?,?,?,?)""",
            listOf(w.kind.code, w.status.code, w.cameraProfileId, w.cameraName, w.cameraConfigSnapshotJson, w.parametersJson, w.photoSetId),
        )
        inputs.forEachIndexed { i, a -> link(c, id, a, AssetRole.INPUT, i) }
        c.touchSet(w.photoSetId)
        c.refreshSet(w.photoSetId)
        id
    }

    private fun link(c: SQLiteConnection, workId: Long, assetId: Long, role: AssetRole, pos: Int) {
        c.run(
            "INSERT INTO creative_work_asset (creative_work_id, media_asset_id, asset_role, position) VALUES (?,?,?,?)",
            listOf(workId, assetId, role.code, pos),
        )
    }

    /**
     * Replaces the outputs, marks the work completed, files the outputs into the work's set and
     * bumps the set to the top, all in one transaction.
     * Returns false (and links nothing) when the work no longer exists, e.g. it was deleted while processing.
     */
    suspend fun complete(workId: Long, outputs: List<Long>): Boolean = db.write { c ->
        if (c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE creative_work_id = ?", listOf(workId)) == 0L) return@write false
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ? AND asset_role = ?", listOf(workId, AssetRole.OUTPUT.code))
        outputs.forEachIndexed { i, a -> link(c, workId, a, AssetRole.OUTPUT, i) }
        c.run(
            "UPDATE creative_work SET status = 2, error_message = NULL, completed_at = $NOW_SQL WHERE creative_work_id = ?",
            listOf(workId),
        )
        val setId = c.queryOne("SELECT photo_set_id FROM creative_work WHERE creative_work_id = ?", listOf(workId)) { it.longOrNull(0) }
            ?: return@write true
        outputs.forEach { c.run("UPDATE media_asset SET photo_set_id = ? WHERE media_asset_id = ?", listOf(setId, it)) }
        c.touchSet(setId)
        c.refreshSet(setId)
        true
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

    suspend fun get(id: Long): WorkWithAssets? = db.read { c -> c.workById(id) }

    fun observe(id: Long): Flow<WorkWithAssets?> = db.observe { c -> c.workById(id) }

    fun observeBadge(): Flow<GalleryBadge> = db.observe { c ->
        GalleryBadge(
            processing = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 1").toInt(),
            unseen = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 2 AND viewed_at IS NULL").toInt(),
        )
    }

    fun observeStudioStats(): Flow<StudioStats> = db.observe { c ->
        StudioStats(
            photos = c.scalarLong("SELECT COUNT(*) FROM media_asset WHERE origin_kind IN (0, 1)").toInt(),
            aiWorks = c.scalarLong("SELECT COUNT(*) FROM creative_work WHERE status = 2 AND work_kind = 1").toInt(),
            gifs = c.scalarLong("SELECT COUNT(*) FROM media_asset WHERE media_kind = 3").toInt(),
        )
    }

    /** Works left in "processing" by a killed process; WorkManager re-queues or fails them. */
    suspend fun processingIds(): List<Long> = db.read { c ->
        c.query("SELECT creative_work_id FROM creative_work WHERE status = 1") { it.getLong(0) }
    }

    /**
     * Deletes a work, its outputs and generated inputs nobody else uses (e.g. a legacy grid's
     * square crop). The set's original is never touched. Returns the deleted assets so files can go.
     */
    suspend fun delete(workId: Long): List<MediaAsset> = db.write { c ->
        val w = c.workById(workId) ?: return@write emptyList()
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ?", listOf(workId))
        c.run("DELETE FROM creative_work WHERE creative_work_id = ?", listOf(workId))
        val setId = w.work.photoSetId
        val root = setId?.let { c.rootOf(it) }
        val orphans = (w.outputs + w.inputs.filter { it.origin == OriginKind.GENERATED })
            .distinctBy { it.id }
            .filter { it.id != root && c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(it.id)) == 0L }
        orphans.forEach { c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(it.id)) }
        setId?.let { c.refreshSet(it) }
        orphans
    }
}