package com.luma.core.database.migration

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.luma.core.database.sql.scalarLong

/** Upgrades databases created from an older docs/database/schema.sql. */
internal object Migrations {
    /** Must match `PRAGMA user_version` at the end of docs/database/schema.sql. */
    const val CURRENT_VERSION = 2L

    fun migrate(conn: SQLiteConnection) {
        var version = conn.scalarLong("PRAGMA user_version")
        while (version < CURRENT_VERSION) {
            steps.getValue(version).forEach { conn.execSQL(it) }
            version++
            conn.execSQL("PRAGMA user_version = $version")
        }
    }

    private val steps: Map<Long, List<String>> = mapOf(
        // v1 -> v2: keep only native / nine-grid / gif, add the portrait cutout camera.
        1L to listOf(
            // User cameras whose built-in base is being removed fall back to the native camera;
            // their own config_json snapshot still carries the effect they were created with.
            """UPDATE camera_profile
               SET base_camera_profile_id = (SELECT camera_profile_id FROM camera_profile WHERE profile_key = 'native')
               WHERE profile_origin = 1
                 AND base_camera_profile_id IN (
                   SELECT camera_profile_id FROM camera_profile
                   WHERE profile_origin = 0 AND profile_key NOT IN ('native', 'nine-grid', 'gif')
                 )""",
            "DELETE FROM camera_profile WHERE profile_origin = 0 AND profile_key NOT IN ('native', 'nine-grid', 'gif')",
            // History keeps its name/config snapshot; only the dangling profile reference is cleared.
            """UPDATE creative_work SET camera_profile_id = NULL
               WHERE camera_profile_id IS NOT NULL
                 AND camera_profile_id NOT IN (SELECT camera_profile_id FROM camera_profile)""",
            """INSERT INTO camera_profile (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
                 base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled
               ) VALUES (3, 'cutout', 0, 2, '抠图', '拍摄人像并自动抠出透明背景', NULL, NULL, '{"preset":"cutout"}', NULL, 20, 1)""",
            "UPDATE camera_profile SET sort_order = 30 WHERE profile_key = 'nine-grid'",
            "UPDATE camera_profile SET sort_order = 40, description = '连续捕捉并生成循环动图' WHERE profile_key = 'gif'",
        ),
    )
}
