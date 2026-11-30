package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_PROFILE_COLS
import com.luma.core.database.mapper.toCameraProfile
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.camera.CameraDeletion
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.Flow

class CameraProfileDao(private val db: LumaDatabase) {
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

    suspend fun getByKey(key: String): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE profile_key = ?", listOf(key)) { it.toCameraProfile() }
    }

    suspend fun customCount(): Int = db.read { c ->
        c.scalarLong("SELECT COUNT(*) FROM camera_profile WHERE profile_origin = 1").toInt()
    }

    suspend fun insertCustom(key: String, name: String, description: String?, base: Long, prompt: String?, configJson: String, kind: CameraKind): Long =
        db.write { c -> insertCustomRow(c, key, name, description, base, prompt, configJson, kind) }

    /** Inserts a custom camera and attaches its draft assets atomically. */
    suspend fun insertCustomWithDraftAssets(
        key: String,
        name: String,
        description: String?,
        base: Long,
        prompt: String?,
        configJson: String,
        kind: CameraKind,
        draftKey: String,
        expectedAssetCount: Int,
    ): Long = db.write { c ->
        val id = insertCustomRow(c, key, name, description, base, prompt, configJson, kind)
        c.run(
            "UPDATE camera_asset SET camera_profile_id = ? WHERE draft_key = ? AND camera_profile_id IS NULL",
            listOf(id, draftKey),
        )
        val attached = c.scalarLong("SELECT changes()").toInt()
        ensure(attached == expectedAssetCount, LumaError.ASSET_FAILED)
        id
    }

    private fun insertCustomRow(
        c: SQLiteConnection,
        key: String,
        name: String,
        description: String?,
        base: Long,
        prompt: String?,
        configJson: String,
        kind: CameraKind,
    ): Long {
        val order = c.scalarLong("SELECT COALESCE(MAX(sort_order), 0) + 10 FROM camera_profile")
        return c.insert(
            """INSERT INTO camera_profile (profile_key, profile_origin, camera_kind, name, description,
               base_camera_profile_id, prompt, config_json, sort_order, is_enabled)
               VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?, 1)""",
            listOf(key, kind.code, name, description, base, prompt, configJson, order),
        )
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

    /**
     * Deletes a custom camera: fails with CAMERA_BUILT_IN for a built-in one and with
     * CAMERA_LAST_APPLIED when it is the only applied, unlocked camera left; a missing camera is
     * ignored. Works that pointed at it keep their snapshot but lose the live reference.
     */
    suspend fun deleteCustom(id: Long) = db.write { c ->
        val camera = c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.toCameraProfile() }
            ?: return@write
        val others = c.scalarLong(
            "SELECT COUNT(*) FROM camera_profile WHERE is_enabled = 1 AND is_unlocked = 1 AND camera_profile_id <> ?",
            listOf(id),
        )
        CameraDeletion.check(camera, others.toInt())?.let { fail(it) }
        c.run(CameraDeleteSql.UNLINK_WORKS, listOf(id))
        c.run(CameraDeleteSql.DETACH_ASSETS, listOf(id))
        c.run(CameraDeleteSql.DELETE_CUSTOM, listOf(id))
    }
}
