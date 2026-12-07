package com.luma.core.database.dao

import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_CATEGORY_COLS
import com.luma.core.database.mapper.CAMERA_PROFILE_COLS
import com.luma.core.database.mapper.toCameraCategory
import com.luma.core.database.mapper.toCameraProfile
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.Flow

class CameraProfileDao(private val db: LumaDatabase) {
    /** System-defined read-only camera categories in display order. */
    fun observeCategories(): Flow<List<CameraCategory>> = db.observe { c ->
        c.query("SELECT $CAMERA_CATEGORY_COLS FROM camera_category ORDER BY sort_order, camera_category_id") {
            it.toCameraCategory()
        }
    }
    /** Unlocked, applied cameras in dial order (idx_camera_profile_display). */
    fun observeEnabled(): Flow<List<CameraProfile>> = db.observe { c ->
        c.query(
            "SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE is_enabled = 1 AND is_unlocked = 1 ORDER BY sort_order, camera_profile_id",
        ) { it.toCameraProfile() }
    }

    /** Every camera, applied or not, locked or not, in dial order. */
    fun observeAll(): Flow<List<CameraProfile>> = db.observe { c ->
        c.query("SELECT $CAMERA_PROFILE_COLS FROM camera_profile ORDER BY sort_order, camera_profile_id") { it.toCameraProfile() }
    }

    suspend fun get(id: Long): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.toCameraProfile() }
    }

    /** Keys of unlocked cameras backed by a resource pack, whose installed files can be refreshed. */
    suspend fun unlockedPackKeys(): List<String> = db.read { c ->
        c.query(
            """SELECT p.profile_key FROM camera_profile p
               WHERE p.is_unlocked = 1 AND (
                 EXISTS (
                   SELECT 1 FROM camera_asset a
                   WHERE a.camera_profile_id = p.camera_profile_id AND a.adapter_key = 'resource_pack'
                 )
                 OR json_extract(p.config_json, '$.workflow.promptPackKey') IS NOT NULL
               )""",
        ) { it.getText(0) }
    }

    suspend fun getByKey(key: String): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE profile_key = ?", listOf(key)) { it.toCameraProfile() }
    }

    /**
     * Applies or hides a camera. Fails with CAMERA_LOCKED when applying a locked camera and with
     * CAMERA_LAST_APPLIED when hiding the only camera left on the dial; a missing camera is ignored.
     */
    suspend fun setEnabled(id: Long, enabled: Boolean) = db.write { c ->
        val unlocked = c.queryOne("SELECT is_unlocked FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.getLong(0) == 1L }
            ?: return@write
        if (enabled) ensure(unlocked, LumaError.CAMERA_LOCKED)
        else {
            val others = c.scalarLong(
                "SELECT COUNT(*) FROM camera_profile WHERE is_enabled = 1 AND is_unlocked = 1 AND camera_profile_id <> ?",
                listOf(id),
            )
            ensure(others > 0, LumaError.CAMERA_LAST_APPLIED)
        }
        c.run("UPDATE camera_profile SET is_enabled = ? WHERE camera_profile_id = ?", listOf(enabled, id))
    }

    suspend fun unlock(id: Long) = db.write { c ->
        c.run("UPDATE camera_profile SET is_unlocked = 1 WHERE camera_profile_id = ?", listOf(id))
    }

    /** Rewrites sort_order so [orderedIds] come first in the given order, ahead of any camera not listed. */
    suspend fun reorder(orderedIds: List<Long>) = db.write { c ->
        val rest = c.query("SELECT camera_profile_id FROM camera_profile ORDER BY sort_order, camera_profile_id") { it.getLong(0) }
            .filterNot { it in orderedIds }
        (orderedIds.distinct() + rest).forEachIndexed { index, id ->
            c.run("UPDATE camera_profile SET sort_order = ? WHERE camera_profile_id = ?", listOf((index + 1) * 10, id))
        }
    }
}
