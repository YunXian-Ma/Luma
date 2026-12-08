-- Luma local media library schema.
-- Requires SQLite 3.37+ for STRICT tables.
-- Timestamps are UTC Unix epoch milliseconds. Media bytes stay in app-private files.
-- Logical references are enforced by the application; this script intentionally has no foreign keys.

PRAGMA journal_mode = WAL;

BEGIN IMMEDIATE;

-- media_asset: app-managed original, imported, and generated image/video files.
CREATE TABLE media_asset (
  -- Stable local identifier for one media file.
  media_asset_id INTEGER PRIMARY KEY,
  -- Media family: 1=image; 2=video; 3=GIF.
  media_kind INTEGER NOT NULL CHECK (media_kind IN (1, 2, 3)),
  -- How the file entered the library: 0=camera; 1=system picker; 2=generated.
  origin_kind INTEGER NOT NULL DEFAULT 0 CHECK (origin_kind IN (0, 1, 2)),
  -- Relative path inside the app-managed storage area; never a temporary content URI.
  storage_path TEXT NOT NULL UNIQUE,
  -- Optional relative path to a cached thumbnail.
  thumbnail_path TEXT,
  -- MIME type such as image/jpeg, image/gif, or video/mp4.
  mime_type TEXT NOT NULL,
  -- Pixel width when the media has image dimensions.
  width_px INTEGER CHECK (width_px IS NULL OR width_px > 0),
  -- Pixel height when the media has image dimensions.
  height_px INTEGER CHECK (height_px IS NULL OR height_px > 0),
  -- Duration in milliseconds for video or animated media, when known.
  duration_ms INTEGER CHECK (duration_ms IS NULL OR duration_ms >= 0),
  -- File size in bytes, when known.
  file_size_bytes INTEGER CHECK (file_size_bytes IS NULL OR file_size_bytes >= 0),
  -- Original capture time in UTC epoch milliseconds, when available.
  captured_at INTEGER,
  -- Time this file was registered in the in-app library, UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Last metadata update time in UTC epoch milliseconds; advanced by a trigger on update.
  updated_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Photo set this file belongs to (original or generated output).
  photo_set_id INTEGER
) STRICT;

-- Recent library materials, optionally filtered by media kind.
CREATE INDEX idx_media_asset_created
  ON media_asset (created_at DESC, media_asset_id DESC);
CREATE INDEX idx_media_asset_kind_created
  ON media_asset (media_kind, created_at DESC, media_asset_id DESC);
-- Files of one photo set (cleanup and set deletion).
CREATE INDEX idx_media_asset_set
  ON media_asset (photo_set_id);

-- camera_category: system-defined camera categories (read-only catalog grouping).
CREATE TABLE camera_category (
  -- Stable local identifier for a system camera category.
  camera_category_id INTEGER PRIMARY KEY,
  -- Stable app-level category key.
  category_key TEXT NOT NULL UNIQUE,
  -- Display labels by language: {"zh":{"name":"…"},"en":{"name":"…"}}.
  labels_json TEXT NOT NULL DEFAULT '{}',
  -- Display ordering of the category filter tabs.
  sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0)
) STRICT;

-- camera_profile: built-in camera/effect presets.
CREATE TABLE camera_profile (
  -- Stable local identifier for a camera profile.
  camera_profile_id INTEGER PRIMARY KEY,
  -- Stable app-level key for a bundled camera profile.
  profile_key TEXT NOT NULL UNIQUE,
  -- Profile origin: 0=built-in; 1=legacy custom retained only for v7 migration cleanup.
  profile_origin INTEGER NOT NULL DEFAULT 0 CHECK (profile_origin IN (0, 1)),
  -- Camera workflow: 0=standard photo; 1=parameter effect; 2=AI; 3=GIF; 4=image split; 5=video.
  camera_kind INTEGER NOT NULL CHECK (camera_kind IN (0, 1, 2, 3, 4, 5)),
  -- Stored profile name, limited to 18 characters; current catalog labels are localized in the UI.
  name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 18),
  -- Short user-facing description of the camera result.
  description TEXT,
  -- Legacy prompt field; current AI prompts come from resource-pack entries.
  prompt TEXT CHECK (prompt IS NULL OR length(prompt) <= 120),
  -- Variable effect configuration; stored as JSON text and validated by the application.
  config_json TEXT NOT NULL DEFAULT '{}',
  -- Cover image URI shown before and after unlock (an APK asset today, a download URL later); null = gradient glyph.
  preview_ref TEXT,
  -- Display ordering within the shared camera catalog.
  sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
  -- Applied flag: 0=hidden from the camera selector; 1=shown. Only unlocked profiles may be applied.
  is_enabled INTEGER NOT NULL DEFAULT 1 CHECK (is_enabled IN (0, 1)),
  -- Profile creation time in UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Last profile update time in UTC epoch milliseconds; advanced by a trigger on update.
  updated_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Unlock flag: 0=locked behind the unlock flow; 1=unlocked.
  is_unlocked INTEGER NOT NULL DEFAULT 1 CHECK (is_unlocked IN (0, 1)),
  -- Display labels by language: {"zh":{"name":"…","description":"…"},"en":{…}}; the UI falls back to name/description.
  labels_json TEXT NOT NULL DEFAULT '{}',
  -- System category id referencing camera_category.camera_category_id.
  category_id INTEGER
) STRICT;

-- Camera selector: applied profiles in their configured order.
CREATE INDEX idx_camera_profile_display
  ON camera_profile (is_enabled, sort_order, camera_profile_id);
-- creative_work: one persisted creation workflow and its editable parameters/results.
CREATE TABLE creative_work (
  -- Stable local identifier for one saved work or creation operation.
  creative_work_id INTEGER PRIMARY KEY,
  -- Work kind: 0=camera photo; 1=AI still; 2=AI motion; 3=GIF; 4=image split; 5=video; 6=video frames; 7=action sequence.
  work_kind INTEGER NOT NULL CHECK (work_kind IN (0, 1, 2, 3, 4, 5, 6, 7)),
  -- Workflow state: 0=draft; 1=processing; 2=completed; 3=failed.
  status INTEGER NOT NULL DEFAULT 0 CHECK (status IN (0, 1, 2, 3)),
  -- Camera profile used to start the work; may be null for gallery-based creation.
  camera_profile_id INTEGER,
  -- Camera name captured at creation time so later profile edits do not rewrite history.
  camera_name_snapshot TEXT,
  -- Camera configuration snapshot used to preserve the original effect settings.
  camera_config_snapshot_json TEXT NOT NULL DEFAULT '{}',
  -- Type-specific parameters such as GIF trim/speed or split layout, stored as JSON text.
  parameters_json TEXT NOT NULL DEFAULT '{}',
  -- Last processing error as a language-neutral code (e.g. NO_PERSON) the UI localizes; null unless failed.
  error_message TEXT,
  -- Number of processing attempts, incremented when the user retries.
  attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
  -- Work creation time in UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Last work update time in UTC epoch milliseconds; advanced by a trigger on update.
  updated_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Time processing completed, in UTC epoch milliseconds.
  completed_at INTEGER,
  -- First time the user opened the completed work; null drives the prototype's unread marker.
  viewed_at INTEGER,
  -- Photo set the work belongs to.
  photo_set_id INTEGER
) STRICT;

-- Main work-library list and type-filtered work lists.
CREATE INDEX idx_creative_work_created
  ON creative_work (created_at DESC, creative_work_id DESC);
CREATE INDEX idx_creative_work_kind_created
  ON creative_work (work_kind, created_at DESC, creative_work_id DESC);
-- Processing and failed/retry queue; query with the same status predicate and sort by status.
CREATE INDEX idx_creative_work_processing_failed_updated
  ON creative_work (status, updated_at DESC)
  WHERE status IN (1, 3);
-- Camera profile joins and profile cleanup.
CREATE INDEX idx_creative_work_camera_profile
  ON creative_work (camera_profile_id);
-- Unseen completed works for the gallery badge.
CREATE INDEX idx_creative_work_unseen_done
  ON creative_work (created_at DESC, creative_work_id DESC)
  WHERE status = 2 AND viewed_at IS NULL;
-- Items of one photo set, newest first.
CREATE INDEX idx_creative_work_set_created
  ON creative_work (photo_set_id, created_at DESC, creative_work_id DESC);

-- creative_work_asset: ordered input/output media links for each creation.
CREATE TABLE creative_work_asset (
  -- Stable local identifier for one media-to-work relationship.
  creative_work_asset_id INTEGER PRIMARY KEY,
  -- Work that consumes or produces the linked media asset.
  creative_work_id INTEGER NOT NULL,
  -- App-managed media file used as input or produced as output.
  media_asset_id INTEGER NOT NULL,
  -- Relationship role: 1=input/source; 2=output/result.
  asset_role INTEGER NOT NULL CHECK (asset_role IN (1, 2)),
  -- Stable order within the work's inputs or outputs, starting at zero.
  position INTEGER NOT NULL DEFAULT 0 CHECK (position >= 0),
  -- A work can have only one input/output at each position.
  UNIQUE (creative_work_id, asset_role, position)
) STRICT;

-- The unique key above serves output/input lookup by work and role.
-- Reverse lookup groups works by original media and checks whether an asset is still referenced.
CREATE INDEX idx_creative_work_asset_media_role
  ON creative_work_asset (media_asset_id, asset_role, creative_work_id);

-- photo_set: one original (底稿) and everything created from it; survives deleting that original.
CREATE TABLE photo_set (
  -- Stable local identifier for one photo set.
  photo_set_id INTEGER PRIMARY KEY,
  -- The original the set started from; NULL once the user deletes it.
  root_media_asset_id INTEGER,
  -- Primary image of the newest item, cached for the gallery grid.
  cover_media_asset_id INTEGER,
  -- Time of the newest item; gallery sort key.
  last_activity_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Set creation time in UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER))
) STRICT;

-- Gallery grid: most recently active sets first.
CREATE INDEX idx_photo_set_activity
  ON photo_set (last_activity_at DESC, photo_set_id DESC);

-- album: user-created albums. The gallery's All and Recent albums are virtual and not stored.
-- album_key and album_origin = 0 are unused since v4 (the official style albums were removed).
CREATE TABLE album (
  -- Stable local identifier for one album.
  album_id INTEGER PRIMARY KEY,
  -- Unused since v4 (was the official album key).
  album_key TEXT UNIQUE,
  -- Album owner: 0=official (unused since v4); 1=user-created.
  album_origin INTEGER NOT NULL CHECK (album_origin IN (0, 1)),
  -- User albums: 1-18 characters.
  name TEXT,
  -- Display order within its origin.
  sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
  -- Album creation time in UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  CHECK (
    (album_origin = 0 AND album_key IS NOT NULL AND name IS NULL)
    OR (album_origin = 1 AND album_key IS NULL AND length(trim(name)) BETWEEN 1 AND 18)
  )
) STRICT;

-- album_photo_set: the user album a set is filed in; a set belongs to at most one album.
CREATE TABLE album_photo_set (
  album_id INTEGER NOT NULL,
  photo_set_id INTEGER NOT NULL,
  -- Time the set was added, UTC epoch milliseconds.
  added_at INTEGER NOT NULL,
  PRIMARY KEY (album_id, photo_set_id)
) STRICT, WITHOUT ROWID;

-- One album per set; also locates a set's album.
CREATE UNIQUE INDEX idx_album_photo_set_one
  ON album_photo_set (photo_set_id);

-- camera_asset: packaged camera materials and legacy custom-camera assets.
CREATE TABLE camera_asset (
  -- Stable local identifier for one camera material.
  camera_asset_id INTEGER PRIMARY KEY,
  -- Camera the asset is attached to; null only for legacy draft or detached rows.
  camera_profile_id INTEGER,
  -- Legacy draft session key; new bundled materials do not use drafts.
  draft_key TEXT,
  -- Asset kind: 0=background; 1=decoration; 2=glow_texture; 3=AI reference.
  asset_kind INTEGER NOT NULL CHECK (asset_kind IN (0, 1, 2, 3)),
  -- App-private relative path to a bundled or legacy asset file.
  storage_path TEXT NOT NULL UNIQUE,
  -- Pixel width of the stored asset.
  width INTEGER NOT NULL,
  -- Pixel height of the stored asset.
  height INTEGER NOT NULL,
  -- Short material description.
  description TEXT NOT NULL,
  -- Source key such as bundled.
  adapter_key TEXT NOT NULL,
  -- Asset creation time in UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER))
) STRICT;

-- Materials attached to a camera profile.
CREATE INDEX idx_camera_asset_camera
  ON camera_asset (camera_profile_id);
-- Legacy draft assets not yet attached to a camera.
CREATE INDEX idx_camera_asset_draft
  ON camera_asset (draft_key);

-- Automatically advance updated_at when an update does not supply a newer value.
-- The +1 fallback keeps the timestamp monotonic if two updates occur in one millisecond.
CREATE TRIGGER trg_media_asset_updated_at
AFTER UPDATE ON media_asset
FOR EACH ROW
WHEN NEW.updated_at = OLD.updated_at
BEGIN
  UPDATE media_asset
     SET updated_at = MAX(
       CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER),
       OLD.updated_at + 1
     )
   WHERE media_asset_id = NEW.media_asset_id;
END;

CREATE TRIGGER trg_camera_profile_updated_at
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
END;

CREATE TRIGGER trg_creative_work_updated_at
AFTER UPDATE ON creative_work
FOR EACH ROW
WHEN NEW.updated_at = OLD.updated_at
BEGIN
  UPDATE creative_work
     SET updated_at = MAX(
       CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER),
       OLD.updated_at + 1
     )
   WHERE creative_work_id = NEW.creative_work_id;
END;

-- System camera categories (read-only).
INSERT INTO camera_category (camera_category_id, category_key, labels_json, sort_order) VALUES
  (1, 'tools', '{"zh":{"name":"基础工具"},"en":{"name":"Tools"}}', 10),
  (2, 'meme', '{"zh":{"name":"梗图动图"},"en":{"name":"Memes & GIF"}}', 20),
  (3, 'portrait', '{"zh":{"name":"次元变身"},"en":{"name":"Portraits"}}', 30),
  (4, 'scene', '{"zh":{"name":"氛围换景"},"en":{"name":"Scenes"}}', 40);

-- Built-in profiles. Code implements the four capture modes; every other camera is data: a row here
-- (labels_json for names, preview_ref for the cover) plus an optional resource pack and asset rows.
INSERT INTO camera_profile (
  camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
  prompt, config_json, preview_ref, sort_order, is_enabled, is_unlocked, labels_json, category_id
) VALUES
  (1, 'native', 0, 0, '原生相机', '拍摄并保存普通照片', NULL,
   '{}',
   'file:///android_asset/camera-covers/native.jpg', 10, 1, 1,
   '{"zh":{"name":"原生","description":"拍下原汁原味的照片"},"en":{"name":"Photo","description":"Just the shot, as it is"}}', 1),
  (3, 'cutout', 0, 2, '抠图', '拍摄人像并自动抠出透明背景', NULL,
   '{"preset":"cutout"}',
   'file:///android_asset/camera-covers/cutout.jpg', 20, 1, 1,
   '{"zh":{"name":"抠图","description":"抠出人像，透明背景"},"en":{"name":"Cutout","description":"Lifts you out on a clear background"}}', 1),
  (4, 'nine-grid', 0, 4, '朋友圈九宫格', '将照片切分为九张图片', NULL,
   '{"rows":3,"columns":3}',
   'file:///android_asset/camera-covers/nine-grid.jpg', 30, 1, 1,
   '{"zh":{"name":"九宫格","description":"切成九张，直接发布"},"en":{"name":"Grid","description":"Splits into 9 tiles, ready to post"}}', 1),
  (5, 'gif', 0, 3, 'GIF 动图', '连续捕捉并生成循环动图', NULL,
   '{"format":"image/gif","loop":true}',
   'file:///android_asset/camera-covers/gif.jpg', 40, 1, 1,
   '{"zh":{"name":"GIF","description":"点一下，录成循环动图"},"en":{"name":"GIF","description":"Tap to capture a looping GIF"}}', 1),
  (6, 'ai-neon-city', 0, 2, 'AI 霓虹都市', '霓虹夜景与漫画光影风格人像', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1004}}',
   'file:///android_asset/camera-covers/ai-neon-city.jpg', 50, 0, 0,
   '{"zh":{"name":"AI 霓虹都市","description":"霓虹夜景与漫画光影风格人像"},"en":{"name":"AI Neon City","description":"Neon-lit city portrait with bold comic shading"}}', 3),
  (8, 'ai-voxel-buddy', 0, 2, 'AI 方块合影', '和方块冒险伙伴来张自拍', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1006}}',
   'file:///android_asset/camera-covers/ai-voxel-buddy.jpg', 70, 0, 0,
   '{"zh":{"name":"AI 方块合影","description":"和方块冒险伙伴来张自拍"},"en":{"name":"AI Voxel Selfie","description":"A selfie with your blocky adventure buddy"}}', 3),
  (9, 'sticker-summer-sky', 0, 2, '夏日天空贴图', '本机抠出人像并合成夏日天空背景', NULL,
   '{"workflow":{"version":1,"nodes":[{"type":"asset","id":"background","assetId":1001,"fit":"COVER","inputs":[]},{"type":"subject","id":"person","inputs":["photo"]},{"type":"blend","id":"person_over_background","inputs":["background","person"],"mode":"NORMAL","opacity":1.0,"placement":"CANVAS","anchorX":0.5,"anchorY":0.5,"scale":1.0,"rotationDeg":0.0}],"output":"person_over_background","mode":"LOCAL_STICKER","generationPrompt":null}}',
   'file:///android_asset/camera-covers/sticker-summer-sky.jpg', 80, 0, 0,
   '{"zh":{"name":"夏日晴空贴图","description":"本地抠图合成夏日晴空背景"},"en":{"name":"Summer Sky","description":"A summer backdrop, composed on-device"}}', 4),
  (10, 'sticker-sakura-city', 0, 2, '樱花城市贴图', '本机抠出人像并合成樱花城市背景', NULL,
   '{"workflow":{"version":1,"nodes":[{"type":"asset","id":"background","assetId":1002,"fit":"COVER","inputs":[]},{"type":"subject","id":"person","inputs":["photo"]},{"type":"blend","id":"person_over_background","inputs":["background","person"],"mode":"NORMAL","opacity":1.0,"placement":"CANVAS","anchorX":0.5,"anchorY":0.5,"scale":1.0,"rotationDeg":0.0}],"output":"person_over_background","mode":"LOCAL_STICKER","generationPrompt":null}}',
   'file:///android_asset/camera-covers/sticker-sakura-city.jpg', 90, 0, 0,
   '{"zh":{"name":"樱花都市贴图","description":"本地抠图合成春日城市背景"},"en":{"name":"Sakura City","description":"A spring city backdrop, composed on-device"}}', 4),
  (11, 'sticker-tropical-island', 0, 2, '热带海岛贴图', '本机抠出人像并合成海岛背景', NULL,
   '{"workflow":{"version":1,"nodes":[{"type":"asset","id":"background","assetId":1003,"fit":"COVER","inputs":[]},{"type":"subject","id":"person","inputs":["photo"]},{"type":"blend","id":"person_over_background","inputs":["background","person"],"mode":"NORMAL","opacity":1.0,"placement":"CANVAS","anchorX":0.5,"anchorY":0.5,"scale":1.0,"rotationDeg":0.0}],"output":"person_over_background","mode":"LOCAL_STICKER","generationPrompt":null}}',
   'file:///android_asset/camera-covers/sticker-tropical-island.jpg', 100, 0, 0,
   '{"zh":{"name":"热带海岛贴图","description":"本地抠图合成海岛背景"},"en":{"name":"Tropical Island","description":"A tropical island backdrop, composed on-device"}}', 4),
  (12, 'ai-action-figure', 0, 2, 'AI 盒装手办', '把你做成限量版收藏手办', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1007}}',
   'file:///android_asset/camera-covers/ai-action-figure.jpg', 110, 0, 0,
   '{"zh":{"name":"AI 盒装手办","description":"把你做成限量版收藏手办"},"en":{"name":"AI Action Figure","description":"Become a limited-edition collectible"}}', 3),
  (13, 'ai-meme-stickers', 0, 2, 'AI 表情包', '四连专属表情包，主角是你', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1008}}',
   'file:///android_asset/camera-covers/ai-meme-stickers.jpg', 120, 0, 0,
   '{"zh":{"name":"AI 表情包","description":"四连专属表情包，主角是你"},"en":{"name":"AI Meme Pack","description":"Four stickers starring you"}}', 2),
  (14, 'ai-renaissance-cat', 0, 2, 'AI 名画贵族', '抱着胖橘猫，入画十六世纪', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1009}}',
   'file:///android_asset/camera-covers/ai-renaissance-cat.jpg', 130, 0, 0,
   '{"zh":{"name":"AI 名画贵族","description":"抱着胖橘猫，入画十六世纪"},"en":{"name":"AI Royal Portrait","description":"A 16th-century masterpiece, fat cat included"}}', 3),
  (15, 'ai-wanted-poster', 0, 2, 'AI 悬赏通缉', '因偷光甜甜圈被全城通缉', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1010}}',
   'file:///android_asset/camera-covers/ai-wanted-poster.jpg', 140, 0, 0,
   '{"zh":{"name":"AI 悬赏通缉","description":"因偷光甜甜圈被全城通缉"},"en":{"name":"AI Wanted Poster","description":"Wanted for stealing all the donuts"}}', 2),
  (16, 'ai-claymation', 0, 2, 'AI 黏土小人', '被捏成定格动画里的黏土人', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1011}}',
   'file:///android_asset/camera-covers/ai-claymation.jpg', 150, 0, 0,
   '{"zh":{"name":"AI 黏土小人","description":"被捏成定格动画里的黏土人"},"en":{"name":"AI Claymation","description":"You, hand-sculpted in clay"}}', 3),
  (17, 'ai-gif-dance', 0, 2, 'AI 魔性摇摆', '四帧魔性扭扭舞，循环到停不下来', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1012,"sprite":{"rows":2,"columns":2,"frameMs":180}}}',
   'file:///android_asset/camera-covers/ai-gif-dance.jpg', 160, 0, 0,
   '{"zh":{"name":"AI 魔性摇摆","description":"四帧魔性扭扭舞，循环到停不下来"},"en":{"name":"AI Wiggle Dance","description":"A four-frame wiggle that never stops"}}', 2),
  (18, 'ai-gif-sneeze', 0, 2, 'AI 喷嚏火箭', '一个喷嚏把自己送上天', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1013,"sprite":{"rows":3,"columns":3,"frameMs":140}}}',
   'file:///android_asset/camera-covers/ai-gif-sneeze.jpg', 170, 0, 0,
   '{"zh":{"name":"AI 喷嚏火箭","description":"一个喷嚏把自己送上天"},"en":{"name":"AI Sneeze Rocket","description":"One sneeze, straight to orbit"}}', 2),
  (19, 'ai-gif-bubblegum', 0, 2, 'AI 泡泡糖爆炸', '吹到最大，糊了一脸', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":1014,"sprite":{"rows":3,"columns":3,"frameMs":140}}}',
   'file:///android_asset/camera-covers/ai-gif-bubblegum.jpg', 180, 0, 0,
   '{"zh":{"name":"AI 泡泡糖爆炸","description":"吹到最大，糊了一脸"},"en":{"name":"AI Bubble Trouble","description":"Blow it big, wear it on your face"}}', 2),
  (20, 'ai-meme-loop-20', 0, 2, 'AI 20格梗图循环', '把下班失败变成 20 格循环梗图', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-loop-20","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":5,"columns":4,"frameMs":180,"frameWidth":240,"frameHeight":300},"splitSpriteSheet":true,"encodeGif":true}}',
   'file:///android_asset/camera-covers/ai-meme-loop-20.jpg', 190, 0, 0,
   '{"zh":{"name":"AI 20格梗图循环","description":"把下班失败变成 20 格循环梗图"},"en":{"name":"AI Meme Loop","description":"A 20-frame loop about failing to clock out"}}', 2),
  (21, 'ai-meme-calm-loop-30', 0, 2, 'AI 30格从容破防', '表面游刃有余，内心汗流浃背', NULL,
   '{"workflow":{"version":1,"nodes":[],"output":"","mode":"AI_CREATIVE","generationPrompt":null,"referenceImageAssetId":null,"promptPackKey":"ai-meme-calm-loop-30","includeReferenceImage":false,"aiInputMode":"FULL_PHOTO","sprite":{"rows":6,"columns":5,"frameMs":220,"frameWidth":240,"frameHeight":300},"splitSpriteSheet":true,"encodeGif":true}}',
   'file:///android_asset/camera-covers/ai-meme-calm-loop-30.jpg', 200, 0, 0,
   '{"zh":{"name":"AI 30格从容破防","description":"表面游刃有余，内心汗流浃背"},"en":{"name":"AI 30-Frame Chill","description":"Calm outside, panicking inside"}}', 2);

INSERT INTO camera_asset (
  camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key
) VALUES
  (1001, 9, NULL, 0, 'assets/sticker_background_summer_sky.jpg', 2160, 4680, 'Summer sky background', 'resource_pack'),
  (1002, 10, NULL, 0, 'assets/sticker_background_sakura_city.jpg', 2160, 4320, 'Sakura city background', 'resource_pack'),
  (1003, 11, NULL, 0, 'assets/sticker_background_tropical_island.jpg', 2160, 3845, 'Tropical island background', 'resource_pack'),
  (1004, 6, NULL, 3, 'assets/ai_reference_neon_city.png', 1664, 2496, 'AI reference: neon comic city composition and pose', 'resource_pack'),
  (1006, 8, NULL, 3, 'assets/ai_reference_voxel_world.png', 1664, 2496, 'AI reference: blocky voxel-world selfie composition', 'resource_pack'),
  (1007, 12, NULL, 3, 'assets/ai_reference_action_figure.png', 1024, 1536, 'AI template: collectible action figure in a blister pack', 'resource_pack'),
  (1008, 13, NULL, 3, 'assets/ai_reference_meme_stickers.png', 1024, 1536, 'AI template: four chibi meme stickers', 'resource_pack'),
  (1009, 14, NULL, 3, 'assets/ai_reference_renaissance_cat.png', 1024, 1536, 'AI template: Renaissance noble holding a crowned fat cat', 'resource_pack'),
  (1010, 15, NULL, 3, 'assets/ai_reference_wanted_poster.png', 1024, 1536, 'AI template: Wild West donut-thief wanted poster', 'resource_pack'),
  (1011, 16, NULL, 3, 'assets/ai_reference_claymation.png', 1024, 1536, 'AI template: claymation character in a clay kitchen', 'resource_pack'),
  (1012, 17, NULL, 3, 'assets/ai_reference_gif_dance.png', 1024, 1024, 'AI sprite sheet: 2x2 wiggle dance frames', 'resource_pack'),
  (1013, 18, NULL, 3, 'assets/ai_reference_gif_sneeze.png', 1024, 1024, 'AI sprite sheet: 3x3 sneeze rocket frames', 'resource_pack'),
  (1014, 19, NULL, 3, 'assets/ai_reference_gif_bubblegum.png', 1024, 1024, 'AI sprite sheet: 3x3 bubble gum pop frames', 'resource_pack');

PRAGMA user_version = 18;

COMMIT;
