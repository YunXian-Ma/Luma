package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_ASSET_COLS
import com.luma.core.database.mapper.toCameraAsset
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.model.camera.CameraAsset

class CameraAssetDao(private val db: LumaDatabase) {
    suspend fun get(id: Long): CameraAsset? = db.read { c ->
        c.queryOne("SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE camera_asset_id = ?", listOf(id)) { it.toCameraAsset() }
    }

    suspend fun getForCameraProfile(profileId: Long): CameraAsset? = db.read { c ->
        c.queryOne(
            "SELECT $CAMERA_ASSET_COLS FROM camera_asset WHERE camera_profile_id = ? ORDER BY camera_asset_id LIMIT 1",
            listOf(profileId),
        ) { it.toCameraAsset() }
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
