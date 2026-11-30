package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_ASSET_COLS
import com.luma.core.database.mapper.toCameraAsset
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.camera.AssetKind
import com.luma.core.model.camera.CameraAsset

class CameraAssetDao(private val db: LumaDatabase) {
    suspend fun insert(draftKey: String, kind: AssetKind, path: String, width: Int, height: Int, description: String, adapterKey: String): Long =
        db.write { c ->
            c.insert(
                """INSERT INTO camera_asset (draft_key, asset_kind, storage_path, width, height, description, adapter_key)
                   VALUES (?,?,?,?,?,?,?)""",
                listOf(draftKey, kind.code, path, width, height, description, adapterKey),
            )
        }

    suspend fun get(id: Long): CameraAsset? = db.read { c ->
        c.queryOne("SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE camera_asset_id = ?", listOf(id)) { it.toCameraAsset() }
    }

    suspend fun listForDraft(draftKey: String): List<CameraAsset> = db.read { c ->
        c.query(
            "SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE draft_key = ? ORDER BY camera_asset_id",
            listOf(draftKey),
        ) { it.toCameraAsset() }
    }

    suspend fun listForCamera(cameraId: Long): List<CameraAsset> = db.read { c ->
        c.query(
            "SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE camera_profile_id = ? ORDER BY camera_asset_id",
            listOf(cameraId),
        ) { it.toCameraAsset() }
    }

    /** Attaches every asset of [draftKey] to the camera just saved from it. Returns the number of rows attached. */
    suspend fun attachDraft(draftKey: String, cameraId: Long): Int = db.write { c ->
        c.run(
            "UPDATE camera_asset SET camera_profile_id = ? WHERE draft_key = ? AND camera_profile_id IS NULL",
            listOf(cameraId, draftKey),
        )
        c.scalarLong("SELECT changes()").toInt()
    }

    /** Clears the camera/draft link of a deleted camera's assets so cleanUnused can later remove them. */
    suspend fun detachCamera(cameraId: Long): Int = db.write { c ->
        c.run("UPDATE camera_asset SET camera_profile_id = NULL, draft_key = NULL WHERE camera_profile_id = ?", listOf(cameraId))
        c.scalarLong("SELECT changes()").toInt()
    }

    /** Every file path a camera_asset row still references. */
    suspend fun knownPaths(): Set<String> = db.read { c ->
        c.query("SELECT storage_path FROM camera_asset") { it.getText(0) }.toSet()
    }

    /**
     * Deletes camera_asset rows with no camera (still a draft asset or detached from a deleted
     * camera) that are not a fresh draft (older than [cutoffMs]) and that no processing/failed
     * work's camera_config_snapshot_json still references by assetId. Returns the storage paths
     * of the rows removed so the caller can delete the files.
     */
    suspend fun deleteUnused(cutoffMs: Long): List<String> = db.write { c ->
        c.query(
            """DELETE FROM camera_asset
               WHERE camera_profile_id IS NULL
                 AND (draft_key IS NULL OR created_at < ?)
                 AND NOT EXISTS (
                   SELECT 1 FROM creative_work w, json_tree(w.camera_config_snapshot_json) jt
                   WHERE w.status IN (1, 3) AND jt.key = 'assetId' AND jt.value = camera_asset.camera_asset_id)
               RETURNING storage_path""",
            listOf(cutoffMs),
        ) { it.getText(0) }
    }
}
