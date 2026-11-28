package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.CAMERA_PROFILE_COLS
import com.luma.core.database.mapper.toCameraProfile
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.flow.Flow

class CameraProfileDao(private val db: LumaDatabase) {
    /** Enabled cameras in selector order (idx_camera_profile_display). */
    fun observeEnabled(): Flow<List<CameraProfile>> = db.observe { c ->
        c.query(
            "SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE is_enabled = 1 ORDER BY profile_origin, sort_order, camera_profile_id",
        ) { it.toCameraProfile() }
    }

    suspend fun get(id: Long): CameraProfile? = db.read { c ->
        c.queryOne("SELECT $CAMERA_PROFILE_COLS FROM camera_profile WHERE camera_profile_id = ?", listOf(id)) { it.toCameraProfile() }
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
