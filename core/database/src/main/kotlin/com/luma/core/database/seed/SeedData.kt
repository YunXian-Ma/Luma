package com.luma.core.database.seed

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.sql.run

/**
 * schema.sql seeds the prototype cameras (ids 1-8). V1.0 additionally ships the parameter
 * effect cameras named in the implementation guide; AI profiles stay disabled (is_enabled = 0).
 */
internal object SeedData {
    fun apply(conn: SQLiteConnection) {
        data class Effect(val id: Int, val key: String, val name: String, val desc: String, val preset: String, val order: Int)
        listOf(
            Effect(9, "bw-cinema", "黑白电影", "高对比黑白与电影颗粒", "bw-cinema", 22),
            Effect(10, "warm-portrait", "暖色人像", "柔和暖调让肤色更通透", "warm-portrait", 24),
            Effect(11, "retro-ccd", "复古 CCD", "高饱和 CCD 数码相机质感", "retro-ccd", 26),
        ).forEach { e ->
            conn.run(
                """INSERT OR IGNORE INTO camera_profile
                   (camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
                    base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled)
                   VALUES (?, ?, 0, 1, ?, ?, NULL, NULL, ?, NULL, ?, 1)""",
                listOf(e.id, e.key, e.name, e.desc, """{"preset":"${e.preset}"}""", e.order),
            )
        }
    }
}
