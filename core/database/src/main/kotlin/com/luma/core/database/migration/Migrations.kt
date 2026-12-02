package com.luma.core.database.migration

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.luma.core.database.sql.scalarLong

/** Upgrades databases created from an older docs/database/schema.sql. */
internal object Migrations {
    /** Must match `PRAGMA user_version` at the end of docs/database/schema.sql. */
    const val CURRENT_VERSION = 9L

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
        // v2 -> v3: photo sets, albums, camera style keys; backfill sets from originals and works.
        2L to listOf(
            "ALTER TABLE media_asset ADD COLUMN photo_set_id INTEGER",
            "CREATE INDEX idx_media_asset_set ON media_asset (photo_set_id)",
            "ALTER TABLE camera_profile ADD COLUMN style_key TEXT",
            "ALTER TABLE creative_work ADD COLUMN photo_set_id INTEGER",
            "CREATE INDEX idx_creative_work_set_created ON creative_work (photo_set_id, created_at DESC, creative_work_id DESC)",
            """CREATE TABLE photo_set (
                 photo_set_id INTEGER PRIMARY KEY,
                 root_media_asset_id INTEGER,
                 cover_media_asset_id INTEGER,
                 last_activity_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
                 created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER))
               ) STRICT""",
            "CREATE INDEX idx_photo_set_activity ON photo_set (last_activity_at DESC, photo_set_id DESC)",
            """CREATE TABLE album (
                 album_id INTEGER PRIMARY KEY,
                 album_key TEXT UNIQUE,
                 album_origin INTEGER NOT NULL CHECK (album_origin IN (0, 1)),
                 name TEXT,
                 sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
                 created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
                 CHECK (
                   (album_origin = 0 AND album_key IS NOT NULL AND name IS NULL)
                   OR (album_origin = 1 AND album_key IS NULL AND length(trim(name)) BETWEEN 1 AND 18)
                 )
               ) STRICT""",
            """CREATE TABLE album_photo_set (
                 album_id INTEGER NOT NULL,
                 photo_set_id INTEGER NOT NULL,
                 added_at INTEGER NOT NULL,
                 PRIMARY KEY (album_id, photo_set_id)
               ) STRICT, WITHOUT ROWID""",
            "CREATE INDEX idx_album_photo_set_set ON album_photo_set (photo_set_id)",
            """INSERT INTO album (album_id, album_key, album_origin, sort_order) VALUES
                 (1, 'stickers', 0, 10), (2, 'grids', 0, 20), (3, 'loops', 0, 30),
                 (4, 'toon', 0, 40), (5, 'anime', 0, 50), (6, 'y2k', 0, 60),
                 (7, 'cyber', 0, 70), (8, 'film', 0, 80), (9, 'pixel', 0, 90)""",
            "UPDATE camera_profile SET style_key = 'stickers' WHERE profile_key = 'cutout'",
            "UPDATE camera_profile SET style_key = 'grids' WHERE profile_key = 'nine-grid'",
            "UPDATE camera_profile SET style_key = 'loops' WHERE profile_key = 'gif'",
            // v2 recorded native photos/videos as completed works whose output was the original itself;
            // in v3 the original alone is the set's first item, so those works would duplicate it.
            """DELETE FROM creative_work WHERE creative_work_id IN (
                 SELECT l.creative_work_id FROM creative_work_asset l
                 JOIN media_asset m ON m.media_asset_id = l.media_asset_id
                 WHERE l.asset_role = 2 AND m.origin_kind IN (0, 1))""",
            "DELETE FROM creative_work_asset WHERE creative_work_id NOT IN (SELECT creative_work_id FROM creative_work)",
            // Every camera/picker original roots its own set; the set id reuses the asset id.
            """INSERT INTO photo_set (photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at)
               SELECT media_asset_id, media_asset_id, media_asset_id, created_at, created_at
               FROM media_asset WHERE origin_kind IN (0, 1)""",
            "UPDATE media_asset SET photo_set_id = media_asset_id WHERE origin_kind IN (0, 1)",
            // Works join the set of the original their first input leads back to: an output used as input
            // is followed to the work that produced it, repeatedly, until a camera/picker original is reached.
            "CREATE TEMP TABLE work_root (creative_work_id INTEGER PRIMARY KEY, photo_set_id INTEGER NOT NULL)",
            """INSERT INTO temp.work_root (creative_work_id, photo_set_id)
               WITH RECURSIVE
                 first_input (creative_work_id, media_asset_id) AS (
                   SELECT w.creative_work_id, (
                     SELECT l.media_asset_id FROM creative_work_asset l
                     WHERE l.creative_work_id = w.creative_work_id AND l.asset_role = 1
                     ORDER BY l.position, l.media_asset_id LIMIT 1)
                   FROM creative_work w
                 ),
                 chain (creative_work_id, media_asset_id, depth) AS (
                   SELECT creative_work_id, media_asset_id, 0 FROM first_input
                   UNION
                   SELECT c.creative_work_id, f.media_asset_id, c.depth + 1
                   FROM chain c
                   JOIN media_asset m ON m.media_asset_id = c.media_asset_id AND m.origin_kind NOT IN (0, 1)
                   JOIN first_input f ON f.creative_work_id = (
                     SELECT l.creative_work_id FROM creative_work_asset l
                     WHERE l.media_asset_id = c.media_asset_id AND l.asset_role = 2
                     ORDER BY l.creative_work_id LIMIT 1)
                   WHERE c.depth < 100
                 )
               SELECT c.creative_work_id, m.media_asset_id
               FROM chain c JOIN media_asset m ON m.media_asset_id = c.media_asset_id AND m.origin_kind IN (0, 1)""",
            """UPDATE creative_work SET photo_set_id = (
                 SELECT r.photo_set_id FROM temp.work_root r WHERE r.creative_work_id = creative_work.creative_work_id)""",
            "DROP TABLE temp.work_root",
            // Works whose input is gone keep a set of their own.
            """INSERT INTO photo_set (photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at)
               SELECT 1000000000 + creative_work_id, NULL, NULL, created_at, created_at
               FROM creative_work WHERE photo_set_id IS NULL""",
            "UPDATE creative_work SET photo_set_id = 1000000000 + creative_work_id WHERE photo_set_id IS NULL",
            """UPDATE media_asset SET photo_set_id = (
                 SELECT w.photo_set_id FROM creative_work_asset l JOIN creative_work w ON w.creative_work_id = l.creative_work_id
                 WHERE l.media_asset_id = media_asset.media_asset_id AND l.asset_role = 2 LIMIT 1)
               WHERE photo_set_id IS NULL""",
            """UPDATE photo_set SET last_activity_at = MAX(last_activity_at, COALESCE(
                 (SELECT MAX(w.created_at) FROM creative_work w WHERE w.photo_set_id = photo_set.photo_set_id), 0))""",
            """UPDATE photo_set SET cover_media_asset_id = COALESCE(
                 (SELECT l.media_asset_id FROM creative_work w
                    JOIN creative_work_asset l ON l.creative_work_id = w.creative_work_id AND l.position = 0
                      AND l.asset_role = CASE WHEN w.work_kind = 4 THEN 1 ELSE 2 END
                  WHERE w.photo_set_id = photo_set.photo_set_id AND w.status = 2
                  ORDER BY w.created_at DESC, w.creative_work_id DESC LIMIT 1),
                 root_media_asset_id)""",
            """INSERT OR IGNORE INTO album_photo_set (album_id, photo_set_id, added_at)
               SELECT a.album_id, w.photo_set_id, MAX(w.created_at)
               FROM creative_work w
               JOIN camera_profile p ON p.camera_profile_id = w.camera_profile_id
               JOIN album a ON a.album_key = p.style_key
               WHERE w.status = 2 AND w.photo_set_id IS NOT NULL
               GROUP BY a.album_id, w.photo_set_id""",
        ),
        // v3 -> v4: official style albums removed; every set belongs to at most one user album.
        3L to listOf(
            "DELETE FROM album_photo_set WHERE album_id IN (SELECT album_id FROM album WHERE album_origin = 0)",
            "DELETE FROM album WHERE album_origin = 0",
            // Keep only the newest membership of each set: latest added_at, then the higher album_id.
            """DELETE FROM album_photo_set WHERE EXISTS (
                 SELECT 1 FROM album_photo_set n
                 WHERE n.photo_set_id = album_photo_set.photo_set_id
                   AND (n.added_at > album_photo_set.added_at
                        OR (n.added_at = album_photo_set.added_at AND n.album_id > album_photo_set.album_id)))""",
            "DROP INDEX idx_album_photo_set_set",
            "CREATE UNIQUE INDEX idx_album_photo_set_one ON album_photo_set (photo_set_id)",
            "ALTER TABLE camera_profile DROP COLUMN style_key",
        ),
        // v4 -> v5: camera unlock flag (every existing camera stays unlocked); built-in and user cameras share one order.
        4L to listOf(
            "ALTER TABLE camera_profile ADD COLUMN is_unlocked INTEGER NOT NULL DEFAULT 1 CHECK (is_unlocked IN (0, 1))",
            "DROP INDEX idx_camera_profile_display",
            "CREATE INDEX idx_camera_profile_display ON camera_profile (is_enabled, sort_order, camera_profile_id)",
        ),
        // v5 -> v6: camera_asset table for camera materials.
        5L to listOf(
            """CREATE TABLE camera_asset (
                 camera_asset_id INTEGER PRIMARY KEY,
                 camera_profile_id INTEGER,
                 draft_key TEXT,
                 asset_kind INTEGER NOT NULL CHECK (asset_kind IN (0, 1, 2)),
                 storage_path TEXT NOT NULL UNIQUE,
                 width INTEGER NOT NULL,
                 height INTEGER NOT NULL,
                 description TEXT NOT NULL,
                 adapter_key TEXT NOT NULL,
                 created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER))
               ) STRICT""",
            "CREATE INDEX idx_camera_asset_camera ON camera_asset (camera_profile_id)",
            "CREATE INDEX idx_camera_asset_draft ON camera_asset (draft_key)",
        ),
        // v6 -> v7: replace development-only custom cameras with the bundled preset catalog.
        6L to listOf(
            """UPDATE creative_work
               SET camera_profile_id = NULL
               WHERE camera_profile_id IN (
                 SELECT camera_profile_id FROM camera_profile WHERE profile_origin = 1
               )""",
            "DELETE FROM camera_asset",
            "DELETE FROM camera_profile WHERE profile_origin = 1",
            """INSERT INTO camera_profile (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
                 base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled, is_unlocked
               ) VALUES
                 (6, 'ai-summer-cartoon', 0, 2, 'AI 霓虹都市', '霓虹夜景与漫画光影风格人像', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null}}',
                  NULL, 50, 0, 0),
                 (7, 'ai-sakura-city', 0, 2, 'AI 暗黑幻想', '暗黑奇幻造型与蓝紫色光影人像', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null}}',
                  NULL, 60, 0, 0),
                 (8, 'ai-tropical-island', 0, 2, 'AI 方块世界', '方块世界构图的趣味人像', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null}}',
                  NULL, 70, 0, 0),
                 (9, 'sticker-summer-sky', 0, 2, '夏日天空贴图', '本机抠出人像并合成夏日天空背景', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[{"type":"asset","id":"background","assetId":1001,"fit":"COVER","inputs":[]},{"type":"subject","id":"person","inputs":["photo"]},{"type":"blend","id":"person_over_background","inputs":["background","person"],"mode":"NORMAL","opacity":1.0,"placement":"CANVAS","anchorX":0.5,"anchorY":0.5,"scale":1.0,"rotationDeg":0.0}],"output":"person_over_background","mode":"LOCAL_STICKER","generationPrompt":null}}',
                  NULL, 80, 0, 0),
                 (10, 'sticker-sakura-city', 0, 2, '樱花城市贴图', '本机抠出人像并合成樱花城市背景', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[{"type":"asset","id":"background","assetId":1002,"fit":"COVER","inputs":[]},{"type":"subject","id":"person","inputs":["photo"]},{"type":"blend","id":"person_over_background","inputs":["background","person"],"mode":"NORMAL","opacity":1.0,"placement":"CANVAS","anchorX":0.5,"anchorY":0.5,"scale":1.0,"rotationDeg":0.0}],"output":"person_over_background","mode":"LOCAL_STICKER","generationPrompt":null}}',
                  NULL, 90, 0, 0),
                 (11, 'sticker-tropical-island', 0, 2, '热带海岛贴图', '本机抠出人像并合成海岛背景', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[{"type":"asset","id":"background","assetId":1003,"fit":"COVER","inputs":[]},{"type":"subject","id":"person","inputs":["photo"]},{"type":"blend","id":"person_over_background","inputs":["background","person"],"mode":"NORMAL","opacity":1.0,"placement":"CANVAS","anchorX":0.5,"anchorY":0.5,"scale":1.0,"rotationDeg":0.0}],"output":"person_over_background","mode":"LOCAL_STICKER","generationPrompt":null}}',
                  NULL, 100, 0, 0)""",
            """INSERT INTO camera_asset (
                 camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key
               ) VALUES
                 (1001, 9, NULL, 0, 'assets/sticker_background_summer_sky.jpg', 2160, 4680, 'Summer sky background', 'bundled'),
                 (1002, 10, NULL, 0, 'assets/sticker_background_sakura_city.jpg', 2160, 4320, 'Sakura city background', 'bundled'),
                 (1003, 11, NULL, 0, 'assets/sticker_background_tropical_island.jpg', 2160, 3845, 'Tropical island background', 'bundled')""",
        ),
        // v7 -> v8: add AI reference assets and move AI prompts into the versioned resource pack.
        7L to listOf(
            """CREATE TABLE camera_asset_v8 (
                 camera_asset_id INTEGER PRIMARY KEY,
                 camera_profile_id INTEGER,
                 draft_key TEXT,
                 asset_kind INTEGER NOT NULL CHECK (asset_kind IN (0, 1, 2, 3)),
                 storage_path TEXT NOT NULL UNIQUE,
                 width INTEGER NOT NULL,
                 height INTEGER NOT NULL,
                 description TEXT NOT NULL,
                 adapter_key TEXT NOT NULL,
                 created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER))
               ) STRICT""",
            "INSERT INTO camera_asset_v8 SELECT * FROM camera_asset",
            "DROP TABLE camera_asset",
            "ALTER TABLE camera_asset_v8 RENAME TO camera_asset",
            "CREATE INDEX idx_camera_asset_camera ON camera_asset (camera_profile_id)",
            "CREATE INDEX idx_camera_asset_draft ON camera_asset (draft_key)",
            "UPDATE camera_asset SET adapter_key = 'resource_pack'",
            """UPDATE camera_profile
               SET config_json = CASE profile_key
                 WHEN 'ai-summer-cartoon' THEN '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1004}}'
                 WHEN 'ai-sakura-city' THEN '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1005}}'
                 WHEN 'ai-tropical-island' THEN '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1006}}'
               END
               WHERE profile_key IN ('ai-summer-cartoon', 'ai-sakura-city', 'ai-tropical-island')""",
            """UPDATE creative_work
               SET camera_config_snapshot_json = CASE camera_profile_id
                 WHEN 6 THEN json_set(json_remove(camera_config_snapshot_json, '$.workflow.generationPrompt'), '$.workflow.referenceImageAssetId', 1004)
                 WHEN 7 THEN json_set(json_remove(camera_config_snapshot_json, '$.workflow.generationPrompt'), '$.workflow.referenceImageAssetId', 1005)
                 WHEN 8 THEN json_set(json_remove(camera_config_snapshot_json, '$.workflow.generationPrompt'), '$.workflow.referenceImageAssetId', 1006)
               END
               WHERE camera_profile_id IN (6, 7, 8)
                 AND json_extract(camera_config_snapshot_json, '$.workflow.mode') = 'AI_CREATIVE'""",
            """INSERT INTO camera_asset (
                 camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key
               ) VALUES
                 (1004, 6, NULL, 3, 'assets/ai_reference_neon_city.png', 1664, 2496, 'AI reference: neon comic city composition and pose', 'resource_pack'),
                 (1005, 7, NULL, 3, 'assets/ai_reference_dark_fantasy.png', 1664, 2496, 'AI reference: dark fantasy portrait and dramatic lighting', 'resource_pack'),
                 (1006, 8, NULL, 3, 'assets/ai_reference_voxel_world.png', 1664, 2496, 'AI reference: blocky voxel-world selfie composition', 'resource_pack')""",
        ),
        // v8 -> v9: align AI camera labels with their reference images while keeping stable profile keys.
        8L to listOf(
            """UPDATE camera_profile
               SET name = CASE profile_key
                     WHEN 'ai-summer-cartoon' THEN 'AI 霓虹都市'
                     WHEN 'ai-sakura-city' THEN 'AI 暗黑幻想'
                     WHEN 'ai-tropical-island' THEN 'AI 方块世界'
                   END,
                   description = CASE profile_key
                     WHEN 'ai-summer-cartoon' THEN '霓虹夜景与漫画光影风格人像'
                     WHEN 'ai-sakura-city' THEN '暗黑奇幻造型与蓝紫色光影人像'
                     WHEN 'ai-tropical-island' THEN '方块世界构图的趣味人像'
                   END
               WHERE profile_key IN ('ai-summer-cartoon', 'ai-sakura-city', 'ai-tropical-island')""",
        ),
    )
}
