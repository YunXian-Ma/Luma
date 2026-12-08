package com.luma.core.database.migration

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.luma.core.database.sql.scalarLong

/** Upgrades databases created from an older docs/database/schema.sql. */
internal object Migrations {
    /** Must match `PRAGMA user_version` at the end of docs/database/schema.sql. */
    const val CURRENT_VERSION = 18L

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
        // v9 -> v10: resource-pack cameras become data-driven (labels_json, preview_ref covers), AI keys are
        // renamed after their templates, and five new AI template cameras are registered.
        9L to listOf(
            "ALTER TABLE camera_profile ADD COLUMN labels_json TEXT NOT NULL DEFAULT '{}'",
            """UPDATE camera_profile SET profile_key = CASE profile_key WHEN 'ai-summer-cartoon' THEN 'ai-neon-city' WHEN 'ai-sakura-city' THEN 'ai-dark-fantasy' WHEN 'ai-tropical-island' THEN 'ai-voxel-buddy' END
               WHERE profile_key IN ('ai-summer-cartoon', 'ai-sakura-city', 'ai-tropical-island')""",
            """UPDATE camera_profile
               SET labels_json = CASE profile_key
                 WHEN 'native' THEN '{"zh":{"name":"原生","description":"拍下原汁原味的照片"},"en":{"name":"Photo","description":"Just the shot, as it is"}}'
                 WHEN 'cutout' THEN '{"zh":{"name":"抠图","description":"抠出人像，透明背景"},"en":{"name":"Cutout","description":"Lifts you out on a clear background"}}'
                 WHEN 'nine-grid' THEN '{"zh":{"name":"九宫格","description":"切成九张，直接发布"},"en":{"name":"Grid","description":"Splits into 9 tiles, ready to post"}}'
                 WHEN 'gif' THEN '{"zh":{"name":"GIF","description":"点一下，录成循环动图"},"en":{"name":"GIF","description":"Tap to capture a looping GIF"}}'
                 WHEN 'ai-neon-city' THEN '{"zh":{"name":"AI 霓虹都市","description":"霓虹夜景与漫画光影风格人像"},"en":{"name":"AI Neon City","description":"Neon-lit city portrait with bold comic shading"}}'
                 WHEN 'ai-dark-fantasy' THEN '{"zh":{"name":"AI 暗黑幻想","description":"暗黑奇幻造型与蓝紫色光影人像"},"en":{"name":"AI Dark Fantasy","description":"Dark fantasy portrait with dramatic blue-violet light"}}'
                 WHEN 'ai-voxel-buddy' THEN '{"zh":{"name":"AI 方块合影","description":"和方块冒险伙伴来张自拍"},"en":{"name":"AI Voxel Selfie","description":"A selfie with your blocky adventure buddy"}}'
                 WHEN 'sticker-summer-sky' THEN '{"zh":{"name":"夏日晴空贴图","description":"本地抠图合成夏日晴空背景"},"en":{"name":"Summer Sky","description":"A summer backdrop, composed on-device"}}'
                 WHEN 'sticker-sakura-city' THEN '{"zh":{"name":"樱花都市贴图","description":"本地抠图合成春日城市背景"},"en":{"name":"Sakura City","description":"A spring city backdrop, composed on-device"}}'
                 WHEN 'sticker-tropical-island' THEN '{"zh":{"name":"热带海岛贴图","description":"本地抠图合成海岛背景"},"en":{"name":"Tropical Island","description":"A tropical island backdrop, composed on-device"}}'
               END,
               preview_ref = CASE profile_key
                 WHEN 'ai-neon-city' THEN 'file:///android_asset/camera-covers/ai-neon-city.jpg'
                 WHEN 'ai-dark-fantasy' THEN 'file:///android_asset/camera-covers/ai-dark-fantasy.jpg'
                 WHEN 'ai-voxel-buddy' THEN 'file:///android_asset/camera-covers/ai-voxel-buddy.jpg'
                 WHEN 'sticker-summer-sky' THEN 'file:///android_asset/camera-covers/sticker-summer-sky.jpg'
                 WHEN 'sticker-sakura-city' THEN 'file:///android_asset/camera-covers/sticker-sakura-city.jpg'
                 WHEN 'sticker-tropical-island' THEN 'file:///android_asset/camera-covers/sticker-tropical-island.jpg'
                 ELSE NULL
               END,
               name = CASE profile_key
                 WHEN 'native' THEN '原生相机'
                 WHEN 'cutout' THEN '抠图'
                 WHEN 'nine-grid' THEN '朋友圈九宫格'
                 WHEN 'gif' THEN 'GIF 动图'
                 WHEN 'ai-neon-city' THEN 'AI 霓虹都市'
                 WHEN 'ai-dark-fantasy' THEN 'AI 暗黑幻想'
                 WHEN 'ai-voxel-buddy' THEN 'AI 方块合影'
                 WHEN 'sticker-summer-sky' THEN '夏日天空贴图'
                 WHEN 'sticker-sakura-city' THEN '樱花城市贴图'
                 WHEN 'sticker-tropical-island' THEN '热带海岛贴图'
               END,
               description = CASE profile_key
                 WHEN 'native' THEN '拍摄并保存普通照片'
                 WHEN 'cutout' THEN '拍摄人像并自动抠出透明背景'
                 WHEN 'nine-grid' THEN '将照片切分为九张图片'
                 WHEN 'gif' THEN '连续捕捉并生成循环动图'
                 WHEN 'ai-neon-city' THEN '霓虹夜景与漫画光影风格人像'
                 WHEN 'ai-dark-fantasy' THEN '暗黑奇幻造型与蓝紫色光影人像'
                 WHEN 'ai-voxel-buddy' THEN '和方块冒险伙伴来张自拍'
                 WHEN 'sticker-summer-sky' THEN '本机抠出人像并合成夏日天空背景'
                 WHEN 'sticker-sakura-city' THEN '本机抠出人像并合成樱花城市背景'
                 WHEN 'sticker-tropical-island' THEN '本机抠出人像并合成海岛背景'
               END
               WHERE profile_key IN ('native', 'cutout', 'nine-grid', 'gif', 'ai-neon-city', 'ai-dark-fantasy', 'ai-voxel-buddy', 'sticker-summer-sky', 'sticker-sakura-city', 'sticker-tropical-island')""",
            """INSERT INTO camera_profile (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
                 base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled, is_unlocked, labels_json
               ) VALUES
                 (12, 'ai-action-figure', 0, 2, 'AI 盒装手办', '把你做成限量版收藏手办', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1007}}',
                  'file:///android_asset/camera-covers/ai-action-figure.jpg', 110, 0, 0,
                  '{"zh":{"name":"AI 盒装手办","description":"把你做成限量版收藏手办"},"en":{"name":"AI Action Figure","description":"Become a limited-edition collectible"}}'),
                 (13, 'ai-meme-stickers', 0, 2, 'AI 表情包', '四连专属表情包，主角是你', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1008}}',
                  'file:///android_asset/camera-covers/ai-meme-stickers.jpg', 120, 0, 0,
                  '{"zh":{"name":"AI 表情包","description":"四连专属表情包，主角是你"},"en":{"name":"AI Meme Pack","description":"Four stickers starring you"}}'),
                 (14, 'ai-renaissance-cat', 0, 2, 'AI 名画贵族', '抱着胖橘猫，入画十六世纪', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1009}}',
                  'file:///android_asset/camera-covers/ai-renaissance-cat.jpg', 130, 0, 0,
                  '{"zh":{"name":"AI 名画贵族","description":"抱着胖橘猫，入画十六世纪"},"en":{"name":"AI Royal Portrait","description":"A 16th-century masterpiece, fat cat included"}}'),
                 (15, 'ai-wanted-poster', 0, 2, 'AI 悬赏通缉', '因偷光甜甜圈被全城通缉', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1010}}',
                  'file:///android_asset/camera-covers/ai-wanted-poster.jpg', 140, 0, 0,
                  '{"zh":{"name":"AI 悬赏通缉","description":"因偷光甜甜圈被全城通缉"},"en":{"name":"AI Wanted Poster","description":"Wanted for stealing all the donuts"}}'),
                 (16, 'ai-claymation', 0, 2, 'AI 黏土小人', '被捏成定格动画里的黏土人', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1011}}',
                  'file:///android_asset/camera-covers/ai-claymation.jpg', 150, 0, 0,
                  '{"zh":{"name":"AI 黏土小人","description":"被捏成定格动画里的黏土人"},"en":{"name":"AI Claymation","description":"You, hand-sculpted in clay"}}')""",
            """INSERT INTO camera_asset (
                 camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key
               ) VALUES
                 (1007, 12, NULL, 3, 'assets/ai_reference_action_figure.png', 1024, 1536, 'AI template: collectible action figure in a blister pack', 'resource_pack'),
                 (1008, 13, NULL, 3, 'assets/ai_reference_meme_stickers.png', 1024, 1536, 'AI template: four chibi meme stickers', 'resource_pack'),
                 (1009, 14, NULL, 3, 'assets/ai_reference_renaissance_cat.png', 1024, 1536, 'AI template: Renaissance noble holding a crowned fat cat', 'resource_pack'),
                 (1010, 15, NULL, 3, 'assets/ai_reference_wanted_poster.png', 1024, 1536, 'AI template: Wild West donut-thief wanted poster', 'resource_pack'),
                 (1011, 16, NULL, 3, 'assets/ai_reference_claymation.png', 1024, 1536, 'AI template: claymation character in a clay kitchen', 'resource_pack')""",
        ),
        // v10 -> v11: retire the dark-fantasy camera (history keeps its snapshot) and add three sprite-sheet GIF cameras.
        10L to listOf(
            "UPDATE creative_work SET camera_profile_id = NULL WHERE camera_profile_id = 7",
            "DELETE FROM camera_asset WHERE camera_asset_id = 1005",
            "DELETE FROM camera_profile WHERE camera_profile_id = 7",
            """INSERT INTO camera_profile (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
                 base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled, is_unlocked, labels_json
               ) VALUES
                 (17, 'ai-gif-dance', 0, 2, 'AI 魔性摇摆', '四帧魔性扭扭舞，循环到停不下来', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1012,"sprite":{"rows":2,"columns":2,"frameMs":180}}}',
                  'file:///android_asset/camera-covers/ai-gif-dance.jpg', 160, 0, 0,
                  '{"zh":{"name":"AI 魔性摇摆","description":"四帧魔性扭扭舞，循环到停不下来"},"en":{"name":"AI Wiggle Dance","description":"A four-frame wiggle that never stops"}}'),
                 (18, 'ai-gif-sneeze', 0, 2, 'AI 喷嚏火箭', '一个喷嚏把自己送上天', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1013,"sprite":{"rows":3,"columns":3,"frameMs":140}}}',
                  'file:///android_asset/camera-covers/ai-gif-sneeze.jpg', 170, 0, 0,
                  '{"zh":{"name":"AI 喷嚏火箭","description":"一个喷嚏把自己送上天"},"en":{"name":"AI Sneeze Rocket","description":"One sneeze, straight to orbit"}}'),
                 (19, 'ai-gif-bubblegum', 0, 2, 'AI 泡泡糖爆炸', '吹到最大，糊了一脸', NULL, NULL,
                  '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1014,"sprite":{"rows":3,"columns":3,"frameMs":140}}}',
                  'file:///android_asset/camera-covers/ai-gif-bubblegum.jpg', 180, 0, 0,
                  '{"zh":{"name":"AI 泡泡糖爆炸","description":"吹到最大，糊了一脸"},"en":{"name":"AI Bubble Trouble","description":"Blow it big, wear it on your face"}}')""",
            """INSERT INTO camera_asset (
                 camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key
               ) VALUES
                 (1012, 17, NULL, 3, 'assets/ai_reference_gif_dance.png', 1024, 1024, 'AI sprite sheet: 2x2 wiggle dance frames', 'resource_pack'),
                 (1013, 18, NULL, 3, 'assets/ai_reference_gif_sneeze.png', 1024, 1024, 'AI sprite sheet: 3x3 sneeze rocket frames', 'resource_pack'),
                 (1014, 19, NULL, 3, 'assets/ai_reference_gif_bubblegum.png', 1024, 1024, 'AI sprite sheet: 3x3 bubble gum pop frames', 'resource_pack')""",
        ),
        // v11 -> v12: the four built-in capture modes get cover art like every resource-pack camera.
        11L to listOf(
            """UPDATE camera_profile SET preview_ref = 'file:///android_asset/camera-covers/' || profile_key || '.jpg'
               WHERE profile_key IN ('native', 'cutout', 'nine-grid', 'gif')""",
        ),
        // v12 -> v13: remove the unused legacy "base camera" relationship from the live schema.
        12L to listOf(
            """CREATE TABLE camera_profile_v13 (
                 camera_profile_id INTEGER PRIMARY KEY,
                 profile_key TEXT NOT NULL UNIQUE,
                 profile_origin INTEGER NOT NULL DEFAULT 0 CHECK (profile_origin IN (0, 1)),
                 camera_kind INTEGER NOT NULL CHECK (camera_kind IN (0, 1, 2, 3, 4, 5)),
                 name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 18),
                 description TEXT,
                 prompt TEXT CHECK (prompt IS NULL OR length(prompt) <= 120),
                 config_json TEXT NOT NULL DEFAULT '{}',
                 preview_ref TEXT,
                 sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
                 is_enabled INTEGER NOT NULL DEFAULT 1 CHECK (is_enabled IN (0, 1)),
                 created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
                 updated_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
                 is_unlocked INTEGER NOT NULL DEFAULT 1 CHECK (is_unlocked IN (0, 1)),
                 labels_json TEXT NOT NULL DEFAULT '{}'
               ) STRICT""",
            """INSERT INTO camera_profile_v13 (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description, prompt,
                 config_json, preview_ref, sort_order, is_enabled, created_at, updated_at, is_unlocked, labels_json
               )
               SELECT camera_profile_id, profile_key, profile_origin, camera_kind, name, description, prompt,
                      config_json, preview_ref, sort_order, is_enabled, created_at, updated_at, is_unlocked, labels_json
               FROM camera_profile""",
            "DROP TABLE camera_profile",
            "ALTER TABLE camera_profile_v13 RENAME TO camera_profile",
            "CREATE INDEX idx_camera_profile_display ON camera_profile (is_enabled, sort_order, camera_profile_id)",
            """CREATE TRIGGER trg_camera_profile_updated_at
               AFTER UPDATE ON camera_profile
               FOR EACH ROW
               WHEN NEW.updated_at = OLD.updated_at
               BEGIN
                 UPDATE camera_profile
                    SET updated_at = MAX(
                      CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER),
                      OLD.updated_at + 1
                    )
                  WHERE camera_profile_id = NEW.camera_profile_id;
               END""",
        ),
        // v13 -> v14: add a prompt-only, full-photo meme camera with independently configured frame/GIF output.
        13L to listOf(
            """INSERT INTO camera_profile (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description, prompt,
                 config_json, preview_ref, sort_order, is_enabled, is_unlocked, labels_json
               ) VALUES (
                 20, 'ai-meme-loop-20', 0, 2, 'AI 20格梗图循环', '把下班失败变成 20 格循环梗图', NULL,
                 '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-loop-20","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":5,"columns":4,"frameMs":120},"splitSpriteSheet":true,"encodeGif":true}}',
                 'file:///android_asset/camera-covers/ai-meme-loop-20.jpg', 190, 0, 0,
                 '{"zh":{"name":"AI 20格梗图循环","description":"把下班失败变成 20 格循环梗图"},"en":{"name":"AI Meme Loop","description":"A 20-frame loop about failing to clock out"}}'
               )""",
        ),
        // v14 -> v15: configure explicit per-frame dimensions (240x300) for ai-meme-loop-20 sprite slicing.
        14L to listOf(
            """UPDATE camera_profile
               SET config_json = '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-loop-20","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":5,"columns":4,"frameMs":120,"frameWidth":240,"frameHeight":300},"splitSpriteSheet":true,"encodeGif":true}}'
               WHERE profile_key = 'ai-meme-loop-20'""",
        ),
        // v15 -> v16: add a 30-frame single-scene coherent meme loop camera (ai-meme-calm-loop-30).
        15L to listOf(
            """INSERT INTO camera_profile (
                 camera_profile_id, profile_key, profile_origin, camera_kind, name, description, prompt,
                 config_json, preview_ref, sort_order, is_enabled, is_unlocked, labels_json
               ) VALUES (
                 21, 'ai-meme-calm-loop-30', 0, 2, 'AI 30格从容破防', '表面游刃有余，内心汗流浃背', NULL,
                 '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-calm-loop-30","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":6,"columns":5,"frameMs":100,"frameWidth":240,"frameHeight":300},"splitSpriteSheet":true,"encodeGif":true}}',
                 'file:///android_asset/camera-covers/ai-meme-calm-loop-30.jpg', 200, 0, 0,
                 '{"zh":{"name":"AI 30格从容破防","description":"表面游刃有余，内心汗流浃背"},"en":{"name":"AI 30-Frame Chill","description":"Calm outside, panicking inside"}}'
               )""",
        ),
        // v16 -> v17: add read-only camera_category system table and assign category_id to every camera.
        16L to listOf(
            """CREATE TABLE camera_category (
                 camera_category_id INTEGER PRIMARY KEY,
                 category_key TEXT NOT NULL UNIQUE,
                 labels_json TEXT NOT NULL DEFAULT '{}',
                 sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0)
               ) STRICT""",
            """INSERT INTO camera_category (camera_category_id, category_key, labels_json, sort_order) VALUES
                 (1, 'tools', '{"zh":{"name":"基础工具"},"en":{"name":"Tools"}}', 10),
                 (2, 'meme', '{"zh":{"name":"梗图动图"},"en":{"name":"Memes & GIF"}}', 20),
                 (3, 'portrait', '{"zh":{"name":"次元变身"},"en":{"name":"Portraits"}}', 30),
                 (4, 'scene', '{"zh":{"name":"氛围换景"},"en":{"name":"Scenes"}}', 40)""",
            "ALTER TABLE camera_profile ADD COLUMN category_id INTEGER",
            "UPDATE camera_profile SET category_id = 1 WHERE profile_key IN ('native', 'cutout', 'nine-grid', 'gif')",
            "UPDATE camera_profile SET category_id = 2 WHERE profile_key IN ('ai-meme-stickers', 'ai-wanted-poster', 'ai-gif-dance', 'ai-gif-sneeze', 'ai-gif-bubblegum', 'ai-meme-loop-20', 'ai-meme-calm-loop-30')",
            "UPDATE camera_profile SET category_id = 3 WHERE profile_key IN ('ai-neon-city', 'ai-voxel-buddy', 'ai-action-figure', 'ai-renaissance-cat', 'ai-claymation')",
            "UPDATE camera_profile SET category_id = 4 WHERE profile_key IN ('sticker-summer-sky', 'sticker-sakura-city', 'sticker-tropical-island')",
        ),
        // v17 -> v18: slow down meme GIF frame durations so expressions read clearly.
        17L to listOf(
            """UPDATE camera_profile
               SET config_json = '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-loop-20","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":5,"columns":4,"frameMs":180,"frameWidth":240,"frameHeight":300},"splitSpriteSheet":true,"encodeGif":true}}'
               WHERE profile_key = 'ai-meme-loop-20'""",
            """UPDATE camera_profile
               SET config_json = '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-calm-loop-30","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":6,"columns":5,"frameMs":220,"frameWidth":240,"frameHeight":300},"splitSpriteSheet":true,"encodeGif":true}}'
               WHERE profile_key = 'ai-meme-calm-loop-30'""",
        ),
    )
}
