"""Checks docs/database/schema.sql and the Kotlin migrations against each other.

1. Builds a fresh database from schema.sql and checks user_version, albums and the unique index.
2. Builds a v2 database from fixtures/schema_v2.sql, inserts representative data, runs the
   v2 -> v3 step and checks the photo-set backfill.
3. Adds user albums to that v3 database, runs the v3 -> v4 step and checks album membership.
4. Runs the v4 -> v5 step and checks the camera unlock flag, the shared camera order and the camera queries.
5. Compares table columns of the migrated and the fresh database.
6. Runs the moments query against captured, imported, and deleted-root fixtures.
7. Runs the original-photo query against camera, picker, generated, video, and GIF fixtures.
8. Checks the v6 camera_asset table (asset_kind CHECK, unique storage_path), v7-to-v8 AI reference assets,
   v8-to-v9 AI display labels, and the v9-to-v10 data-driven catalog (labels_json, preview_ref covers,
   renamed AI keys, five new AI template cameras),
   resource-kind separation, the v13-to-v14 prompt-only meme camera, and runs the real
   deleteUnused SQL from CameraAssetDao.kt against processing/failed/completed references, fresh
   and stale drafts, and a camera-attached asset.
Run from the repository root: python docs/database/verify_migrations.py
"""
import io
import json
import re
import sqlite3
import sys

ROOT = "."
MIGRATIONS = f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt"
CURRENT = 17


def read(path):
    return io.open(path, encoding="utf-8").read()


def migration_steps():
    kt = read(MIGRATIONS)
    steps = {}
    for m in re.finditer(r"(\d+)L to listOf\((.*?)\n        \),", kt, re.S):
        body = m.group(2)
        stmts = [a or b for a, b in re.findall(r'"""(.*?)"""|"((?:[^"\\]|\\.)*)"', body, re.S)]
        steps[int(m.group(1))] = [s for s in stmts if s.strip()]
    return steps


def columns(conn):
    out = {}
    for (name,) in conn.execute("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name"):
        out[name] = [r[1] for r in conn.execute(f"PRAGMA table_info({name})")]
    return out


def fail(msg):
    print("FAIL:", msg)
    sys.exit(1)


if sqlite3.sqlite_version_info < (3, 35, 0):
    fail(f"SQLite {sqlite3.sqlite_version} is too old; DROP COLUMN needs 3.35+")

STEPS = migration_steps()


def migrate(conn, target):
    version = conn.execute("PRAGMA user_version").fetchone()[0]
    conn.execute("BEGIN IMMEDIATE")
    while version < target:
        if version not in STEPS:
            fail(f"no migration step for version {version}")
        for s in STEPS[version]:
            conn.execute(s)
        version += 1
        conn.execute(f"PRAGMA user_version = {version}")
    conn.execute("COMMIT")


fresh = sqlite3.connect(":memory:")
fresh.executescript(read(f"{ROOT}/docs/database/schema.sql"))
if fresh.execute("PRAGMA user_version").fetchone()[0] != CURRENT:
    fail(f"schema.sql must end at user_version {CURRENT}")
camera_rows = {
    row[1]: (row[0], row[2], row[3], row[4], row[5], row[6])
    for row in fresh.execute(
        "SELECT camera_profile_id, profile_key, profile_origin, camera_kind, config_json, is_enabled, is_unlocked "
        "FROM camera_profile"
    )
}
AI_KEYS = {
    "ai-neon-city": (6, 1004, "AI 霓虹都市", "霓虹夜景与漫画光影风格人像"),
    "ai-voxel-buddy": (8, 1006, "AI 方块合影", "和方块冒险伙伴来张自拍"),
    "ai-action-figure": (12, 1007, "AI 盒装手办", "把你做成限量版收藏手办"),
    "ai-meme-stickers": (13, 1008, "AI 表情包", "四连专属表情包，主角是你"),
    "ai-renaissance-cat": (14, 1009, "AI 名画贵族", "抱着胖橘猫，入画十六世纪"),
    "ai-wanted-poster": (15, 1010, "AI 悬赏通缉", "因偷光甜甜圈被全城通缉"),
    "ai-claymation": (16, 1011, "AI 黏土小人", "被捏成定格动画里的黏土人"),
    "ai-gif-dance": (17, 1012, "AI 魔性摇摆", "四帧魔性扭扭舞，循环到停不下来"),
    "ai-gif-sneeze": (18, 1013, "AI 喷嚏火箭", "一个喷嚏把自己送上天"),
    "ai-gif-bubblegum": (19, 1014, "AI 泡泡糖爆炸", "吹到最大，糊了一脸"),
    "ai-meme-loop-20": (20, None, "AI 20格梗图循环", "把下班失败变成 20 格循环梗图"),
    "ai-meme-calm-loop-30": (21, None, "AI 30格从容破防", "表面游刃有余，内心汗流浃背"),
}
STICKER_KEYS = {"sticker-summer-sky": 9, "sticker-sakura-city": 10, "sticker-tropical-island": 11}
expected_camera_keys = {"native", "cutout", "nine-grid", "gif"} | set(AI_KEYS) | set(STICKER_KEYS)
if set(camera_rows) != expected_camera_keys:
    fail(f"fresh catalog profiles must be {sorted(expected_camera_keys)}, got {sorted(camera_rows)}")
expected_profile_ids = {key: value[0] for key, value in AI_KEYS.items()} | STICKER_KEYS
expected_ai_reference_ids = {key: value[1] for key, value in AI_KEYS.items() if value[1] is not None}
expected_ai_labels = {key: (value[2], value[3]) for key, value in AI_KEYS.items()}
for key, expected_id in expected_profile_ids.items():
    profile_id, origin, kind, config_json, enabled, unlocked = camera_rows[key]
    if (profile_id, origin, kind, enabled, unlocked) != (expected_id, 0, 2, 0, 0):
        fail(f"{key} must be a locked, unapplied built-in AI camera with id {expected_id}")
    try:
        workflow = json.loads(config_json)["workflow"]
    except (ValueError, KeyError, TypeError):
        fail(f"{key} must contain a valid workflow config")
    if key.startswith("ai-"):
        if workflow.get("mode") != "AI_CREATIVE":
            fail(f"{key} must use an AI_CREATIVE workflow")
        if key in expected_ai_reference_ids:
            if workflow.get("referenceImageAssetId") != expected_ai_reference_ids[key]:
                fail(f"{key} must use its AI reference image from the resource pack")
        elif workflow.get("referenceImageAssetId") is not None or workflow.get("promptPackKey") != key:
            fail(f"{key} must use a prompt-only pack without a reference image")
        if workflow.get("generationPrompt") not in (None, ""):
            fail(f"{key} prompt must come from the resource pack, not a duplicated camera config")
        if key == "ai-meme-loop-20":
            if (
                workflow.get("includeReferenceImage") is not False
                or workflow.get("aiInputMode") != "FULL_PHOTO"
                or workflow.get("sprite") != {"rows": 5, "columns": 4, "frameMs": 120, "frameWidth": 240, "frameHeight": 300}
                or workflow.get("splitSpriteSheet") is not True
                or workflow.get("encodeGif") is not True
            ):
                fail(f"{key} must use the configured full-photo, 5x4 split-to-GIF workflow")
        if key == "ai-meme-calm-loop-30":
            if (
                workflow.get("includeReferenceImage") is not False
                or workflow.get("aiInputMode") != "FULL_PHOTO"
                or workflow.get("sprite") != {"rows": 6, "columns": 5, "frameMs": 100, "frameWidth": 240, "frameHeight": 300}
                or workflow.get("splitSpriteSheet") is not True
                or workflow.get("encodeGif") is not True
            ):
                fail(f"{key} must use the configured full-photo, 6x5 split-to-GIF workflow")
    else:
        if workflow.get("mode") != "LOCAL_STICKER":
            fail(f"{key} must use a LOCAL_STICKER workflow")
        background_ids = [
            node["assetId"] for node in workflow.get("nodes", [])
            if node.get("type") == "asset" and node.get("id") == "background"
        ]
        if background_ids != [{"sticker-summer-sky": 1001, "sticker-sakura-city": 1002, "sticker-tropical-island": 1003}[key]]:
            fail(f"{key} must reference its bundled background asset")
new_assets = fresh.execute(
    "SELECT camera_asset_id, camera_profile_id, asset_kind, storage_path, width, height, adapter_key "
    "FROM camera_asset ORDER BY camera_asset_id"
).fetchall()
expected_assets = [
    (1001, 9, 0, "assets/sticker_background_summer_sky.jpg", 2160, 4680, "resource_pack"),
    (1002, 10, 0, "assets/sticker_background_sakura_city.jpg", 2160, 4320, "resource_pack"),
    (1003, 11, 0, "assets/sticker_background_tropical_island.jpg", 2160, 3845, "resource_pack"),
    (1004, 6, 3, "assets/ai_reference_neon_city.png", 1664, 2496, "resource_pack"),
    (1006, 8, 3, "assets/ai_reference_voxel_world.png", 1664, 2496, "resource_pack"),
    (1007, 12, 3, "assets/ai_reference_action_figure.png", 1024, 1536, "resource_pack"),
    (1008, 13, 3, "assets/ai_reference_meme_stickers.png", 1024, 1536, "resource_pack"),
    (1009, 14, 3, "assets/ai_reference_renaissance_cat.png", 1024, 1536, "resource_pack"),
    (1010, 15, 3, "assets/ai_reference_wanted_poster.png", 1024, 1536, "resource_pack"),
    (1011, 16, 3, "assets/ai_reference_claymation.png", 1024, 1536, "resource_pack"),
    (1012, 17, 3, "assets/ai_reference_gif_dance.png", 1024, 1024, "resource_pack"),
    (1013, 18, 3, "assets/ai_reference_gif_sneeze.png", 1024, 1024, "resource_pack"),
    (1014, 19, 3, "assets/ai_reference_gif_bubblegum.png", 1024, 1024, "resource_pack"),
]
if new_assets != expected_assets:
    fail(f"fresh catalog camera_asset rows must match the typed resource pack: {new_assets}")
if fresh.execute("SELECT COUNT(*) FROM camera_asset WHERE camera_profile_id = 20").fetchone()[0] != 0:
    fail("ai-meme-loop-20 must not require a camera_asset reference image")
if fresh.execute("SELECT COUNT(*) FROM camera_profile WHERE profile_origin = 1").fetchone()[0] != 0:
    fail("fresh catalog must contain built-in cameras only")
if fresh.execute("SELECT COUNT(*) FROM album").fetchone()[0] != 0:
    fail("a fresh database must not seed any album")
if "style_key" in columns(fresh)["camera_profile"]:
    fail("camera_profile.style_key must be gone")
unique_indexes = [r[1] for r in fresh.execute("PRAGMA index_list(album_photo_set)") if r[2] == 1]
if "idx_album_photo_set_one" not in unique_indexes:
    fail(f"album_photo_set needs the unique index idx_album_photo_set_one, has {unique_indexes}")

old = sqlite3.connect(":memory:")
old.executescript(read(f"{ROOT}/docs/database/fixtures/schema_v2.sql"))
old.executescript("""
INSERT INTO media_asset (media_asset_id, media_kind, origin_kind, storage_path, mime_type, created_at) VALUES
  (10, 1, 0, 'originals/a.jpg', 'image/jpeg', 1000),
  (11, 1, 1, 'originals/b.jpg', 'image/jpeg', 2000),
  (12, 2, 0, 'originals/c.mp4', 'video/mp4', 2500),
  (20, 1, 2, 'outputs/cut.png', 'image/png', 1100),
  (21, 1, 2, 'outputs/t1.jpg', 'image/jpeg', 1200),
  (22, 3, 2, 'outputs/loop.gif', 'image/gif', 1300),
  (23, 1, 2, 'outputs/frame.jpg', 'image/jpeg', 1300);
INSERT INTO creative_work (creative_work_id, work_kind, status, camera_profile_id, created_at) VALUES
  (1, 1, 2, 3, 1100),
  (2, 4, 2, 4, 1200),
  (3, 3, 2, NULL, 1300),
  (4, 6, 3, NULL, 1400),
  (5, 0, 2, 1, 1500),
  (6, 6, 2, NULL, 1300),
  (7, 5, 2, 1, 2500);
INSERT INTO creative_work_asset (creative_work_id, media_asset_id, asset_role, position) VALUES
  (1, 10, 1, 0), (1, 20, 2, 0),
  (2, 10, 1, 0), (2, 21, 2, 0),
  (3, 20, 1, 0), (3, 22, 2, 0),
  (4, 99, 1, 0),
  (5, 11, 1, 0), (5, 11, 2, 0),
  (6, 22, 1, 0), (6, 23, 2, 0),
  (7, 12, 1, 0), (7, 12, 2, 0);
""")
old.commit()
migrate(old, 3)


def one(sql, *args):
    return old.execute(sql, args).fetchone()[0]


if one("SELECT photo_set_id FROM media_asset WHERE media_asset_id = 10") != 10:
    fail("original 10 must root set 10")
if one("SELECT photo_set_id FROM media_asset WHERE media_asset_id = 11") != 11:
    fail("picker original 11 must root set 11")
for work_id, set_id in [(1, 10), (2, 10), (3, 10), (6, 10)]:
    if one("SELECT photo_set_id FROM creative_work WHERE creative_work_id = ?", work_id) != set_id:
        fail(f"work {work_id} should be in set {set_id}")
# v2 native photo/video works whose output was the original itself are dropped; the originals stay.
if one("SELECT COUNT(*) FROM creative_work WHERE creative_work_id IN (5, 7)") != 0:
    fail("legacy works with an original as output must be removed")
if one("SELECT COUNT(*) FROM creative_work_asset WHERE creative_work_id IN (5, 7)") != 0:
    fail("links of removed legacy works must be removed")
for asset_id in (11, 12):
    if one("SELECT root_media_asset_id FROM photo_set WHERE photo_set_id = ?", asset_id) != asset_id:
        fail(f"original {asset_id} must remain and root set {asset_id}")
if one("SELECT photo_set_id FROM creative_work WHERE creative_work_id = 4") != 1000000004:
    fail("work with a dangling input must get its own set")
if one("SELECT COUNT(*) FROM photo_set WHERE photo_set_id = 1000000004") != 1:
    fail("own set for work 4 missing")
if one("SELECT COUNT(*) FROM photo_set WHERE photo_set_id > 1000000000") != 1:
    fail("only work 4 may get its own set")
for asset_id in (20, 21, 22, 23):
    if one("SELECT photo_set_id FROM media_asset WHERE media_asset_id = ?", asset_id) != 10:
        fail(f"output {asset_id} should be in set 10")
if one("SELECT last_activity_at FROM photo_set WHERE photo_set_id = 10") != 1300:
    fail("set 10 last activity should be its newest work")
members = sorted(old.execute("SELECT a.album_key, m.photo_set_id FROM album_photo_set m JOIN album a ON a.album_id = m.album_id").fetchall())
if members != [("grids", 10), ("stickers", 10)]:
    fail(f"official album members at v3: {members}")

# v3 allowed a set in several albums: set 10 in two user albums, set 11 in two albums with the same added_at.
old.executescript("""
INSERT INTO album (album_id, album_origin, name, sort_order) VALUES (20, 1, 'Trip', 10), (21, 1, 'Family', 20);
INSERT INTO album_photo_set (album_id, photo_set_id, added_at) VALUES
  (20, 10, 5000), (21, 10, 6000), (20, 11, 7000), (21, 11, 7000);
""")
old.commit()
migrate(old, 4)
# A user camera created at v4 sorts after the built-ins; the v5 step keeps that order.
old.execute(
    "INSERT INTO camera_profile (profile_key, profile_origin, camera_kind, name, base_camera_profile_id, sort_order) "
    "VALUES ('custom-a', 1, 1, 'A', 1, 110)"
)
old.commit()
migrate(old, 6)
custom_a_id = old.execute("SELECT camera_profile_id FROM camera_profile WHERE profile_key = 'custom-a'").fetchone()[0]
old.execute(
    "INSERT INTO camera_asset (camera_asset_id, camera_profile_id, asset_kind, storage_path, width, height, description, adapter_key) "
    "VALUES (900, ?, 0, 'assets/custom-a.png', 16, 16, 'old user asset', 'legacy')",
    (custom_a_id,),
)
old.execute(
    "INSERT INTO creative_work (creative_work_id, work_kind, status, camera_profile_id, created_at, photo_set_id) "
    "VALUES (8, 1, 2, ?, 3000, 10)",
    (custom_a_id,),
)
old.commit()
old_media_count = old.execute("SELECT COUNT(*) FROM media_asset").fetchone()[0]
old_set_count = old.execute("SELECT COUNT(*) FROM photo_set").fetchone()[0]
migrate(old, 7)
legacy_ai_works = [
    (9, 6, 1, "AI 夏日卡通", "legacy summer prompt"),
    (10, 7, 3, "AI 樱花城市", "legacy sakura prompt"),
]
for work_id, profile_id, status, name, prompt in legacy_ai_works:
    snapshot = json.dumps({
        "workflow": {
            "version": 1,
            "nodes": [],
            "output": "",
            "mode": "AI_CREATIVE",
            "generationPrompt": prompt,
        }
    })
    old.execute(
        "INSERT INTO creative_work (creative_work_id, work_kind, status, camera_profile_id, "
        "camera_name_snapshot, camera_config_snapshot_json, created_at, photo_set_id) "
        "VALUES (?, 1, ?, ?, ?, ?, 4000, 10)",
        (work_id, status, profile_id, name, snapshot),
    )
old.commit()
migrate(old, CURRENT)
if old.execute("SELECT COUNT(*) FROM camera_profile WHERE profile_origin = 1").fetchone()[0] != 0:
    fail("v6-to-v7 must delete unshipped user-created cameras")
if old.execute("SELECT COUNT(*) FROM camera_asset WHERE camera_asset_id = 900").fetchone()[0] != 0:
    fail("v6-to-v7 must delete assets attached to unshipped user-created cameras")
if old.execute("SELECT camera_profile_id FROM creative_work WHERE creative_work_id = 8").fetchone()[0] is not None:
    fail("v6-to-v7 must unlink custom camera references from preserved work history")
if old.execute("SELECT status FROM creative_work WHERE creative_work_id = 8").fetchone()[0] != 2:
    fail("v6-to-v7 must preserve completed work history")
if old.execute("SELECT COUNT(*) FROM media_asset").fetchone()[0] != old_media_count:
    fail("v6-to-v7 must preserve all existing media")
if old.execute("SELECT COUNT(*) FROM photo_set").fetchone()[0] != old_set_count:
    fail("v6-to-v7 must preserve all existing photo sets")

for work_id, reference_id, status in ((9, 1004, 1), (10, 1005, 3)):
    row = old.execute(
        "SELECT status, camera_config_snapshot_json FROM creative_work WHERE creative_work_id = ?", (work_id,)
    ).fetchone()
    if row[0] != status:
        fail(f"v7-to-v8 must preserve the status of AI work {work_id}")
    snapshot = row[1]
    workflow = json.loads(snapshot)["workflow"]
    if workflow.get("referenceImageAssetId") != reference_id:
        fail(f"v7-to-v8 must migrate AI work {work_id} to reference asset {reference_id}")
    if workflow.get("generationPrompt") not in (None, ""):
        fail(f"v7-to-v8 must remove the inline prompt from AI work {work_id}")

for conn, label in ((fresh, "fresh"), (old, "migrated")):
    states = {
        row[0]: (row[1], row[2])
        for row in conn.execute("SELECT profile_key, is_enabled, is_unlocked FROM camera_profile")
    }
    for key, expected_label in expected_ai_labels.items():
        actual_label = conn.execute(
            "SELECT name, description FROM camera_profile WHERE profile_key = ?", (key,)
        ).fetchone()
        if actual_label != expected_label:
            fail(f"{label} {key} must use its reference-matched display label: {actual_label}")
    for key, cover, labels_json in conn.execute("SELECT profile_key, preview_ref, labels_json FROM camera_profile"):
        labels = json.loads(labels_json)
        if not labels.get("zh", {}).get("name") or not labels.get("en", {}).get("name"):
            fail(f"{label} {key} must carry zh and en labels in labels_json")
        expected_cover = f"file:///android_asset/camera-covers/{key}.jpg"
        if cover != expected_cover:
            fail(f"{label} {key} must point preview_ref at its pack cover, got {cover}")
    for key in ("native", "cutout", "nine-grid", "gif"):
        if states.get(key) != (1, 1):
            fail(f"{label} catalog must preserve the existing {key} enabled/unlocked state")
    for key in expected_profile_ids:
        if states.get(key) != (0, 0):
            fail(f"{label} catalog must seed {key} locked and unapplied")
    cats = conn.execute("SELECT camera_category_id, category_key FROM camera_category ORDER BY sort_order").fetchall()
    if cats != [(1, "tools"), (2, "meme"), (3, "portrait"), (4, "scene")]:
        fail(f"{label} camera_category rows mismatch: {cats}")
    uncategorized = conn.execute("SELECT profile_key FROM camera_profile WHERE category_id IS NULL").fetchall()
    if uncategorized:
        fail(f"{label} every camera_profile must have a category_id, missing: {uncategorized}")
    assets = conn.execute(
        "SELECT camera_asset_id, camera_profile_id, asset_kind, storage_path, width, height, adapter_key "
        "FROM camera_asset ORDER BY camera_asset_id"
    ).fetchall()
    if assets != expected_assets:
        fail(f"{label} catalog must contain the typed resource-pack assets: {assets}")
    for key, reference_id in expected_ai_reference_ids.items():
        config_json = conn.execute(
            "SELECT config_json FROM camera_profile WHERE profile_key = ?", (key,)
        ).fetchone()[0]
        workflow = json.loads(config_json)["workflow"]
        if workflow.get("mode") != "AI_CREATIVE" or workflow.get("referenceImageAssetId") != reference_id:
            fail(f"{label} {key} must point to AI reference asset {reference_id}")
        if workflow.get("generationPrompt") not in (None, ""):
            fail(f"{label} {key} must load its prompt from the resource pack")

if one("SELECT COUNT(*) FROM album WHERE album_origin = 0") != 0:
    fail("official albums must be removed")
if one("SELECT COUNT(*) FROM album WHERE album_origin = 1") != 2:
    fail("user albums must be kept")
members = sorted(old.execute("SELECT album_id, photo_set_id FROM album_photo_set").fetchall())
if members != [(21, 10), (21, 11)]:
    fail(f"each set keeps only its newest membership (ties: higher album_id): {members}")
try:
    old.execute("INSERT INTO album_photo_set (album_id, photo_set_id, added_at) VALUES (20, 10, 1)")
    fail("a second album for the same set must be rejected")
except sqlite3.IntegrityError:
    pass
if old.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
    fail("integrity_check failed after migration")

# The album summary queries AlbumDao builds: run the real join/where strings from the source,
# composed the way AlbumDao.summary() does, so an ambiguous alias fails here instead of on a phone.
dao_src = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/AlbumDao.kt")
media_src = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/mapper/MediaMapper.kt")
cols = re.search(r'MEDIA_COLS =\s*"([^"]+)"', media_src)
user_part = re.search(r'AlbumRef\.User\(id\), name, "(JOIN [^"]+)", "(WHERE [^"]+)"', dao_src)
if not cols or not user_part:
    fail("cannot find MEDIA_COLS or the user-album join in AlbumDao.kt")
media_cols = ", ".join(f"m.{c}" for c in cols.group(1).split(", "))
shapes = [("", "", ()), ("", "WHERE s.last_activity_at >= ?", (0,)), (user_part.group(1), user_part.group(2), (21,))]
for join, where, args in shapes:
    try:
        old.execute(f"SELECT COUNT(*) FROM photo_set s {join} {where}", args).fetchone()
        old.execute(
            f"SELECT {media_cols} FROM photo_set s {join} JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id "
            f"{where} ORDER BY s.last_activity_at DESC, s.photo_set_id DESC LIMIT 3",
            args,
        ).fetchall()
    except sqlite3.Error as e:
        fail(f"album summary query [{join} {where}] fails: {e}")

if columns(old) != columns(fresh):
    fail(f"column mismatch:\nmigrated={columns(old)}\nfresh={columns(fresh)}")

for conn in (old, fresh):
    index = [r[2] for r in conn.execute("PRAGMA index_info(idx_camera_profile_display)")]
    if index != ["is_enabled", "sort_order", "camera_profile_id"]:
        fail(f"idx_camera_profile_display must follow the shared camera order: {index}")
try:
    fresh.execute("UPDATE camera_profile SET is_unlocked = 2 WHERE camera_profile_id = 1")
    fail("is_unlocked must only accept 0 or 1")
except sqlite3.IntegrityError:
    pass

# The camera queries CameraProfileDao builds, run against a locked camera and a reordered list.
camera_src = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/CameraProfileDao.kt")
camera_mapper = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/mapper/CameraProfileMapper.kt")
camera_cols = re.search(r'CAMERA_PROFILE_COLS =\s*"([^"]+)"', camera_mapper)
enabled_query = re.search(r'fun observeEnabled\(\).*?"(SELECT[^"]+)"', camera_src, re.S)
all_query = re.search(r'fun observeAll\(\).*?"(SELECT[^"]+)"', camera_src, re.S)
if not camera_cols or not enabled_query or not all_query:
    fail("cannot find the camera queries in CameraProfileDao.kt")
fresh.execute("UPDATE camera_profile SET is_unlocked = 0 WHERE profile_key = 'gif'")
fresh.execute("UPDATE camera_profile SET is_enabled = 0 WHERE profile_key = 'cutout'")
fresh.execute("UPDATE camera_profile SET sort_order = 5 WHERE profile_key = 'nine-grid'")


def camera_keys(template):
    sql = template.replace("$CAMERA_PROFILE_COLS", camera_cols.group(1))
    return [r[1] for r in fresh.execute(sql).fetchall()]


if camera_keys(enabled_query.group(1)) != ["nine-grid", "native"]:
    fail("the dial must list unlocked, applied cameras in the shared sort_order")
if camera_keys(all_query.group(1)) != [
    "nine-grid", "native", "cutout", "gif",
    "ai-neon-city", "ai-voxel-buddy",
    "sticker-summer-sky", "sticker-sakura-city", "sticker-tropical-island",
    "ai-action-figure", "ai-meme-stickers", "ai-renaissance-cat", "ai-wanted-poster", "ai-claymation",
    "ai-gif-dance", "ai-gif-sneeze", "ai-gif-bubblegum", "ai-meme-loop-20", "ai-meme-calm-loop-30",
]:
    fail("the manager must list every built-in camera in the shared sort_order")

fresh.executescript("""
INSERT INTO media_asset (media_asset_id, media_kind, origin_kind, storage_path, thumbnail_path, mime_type, captured_at, created_at, photo_set_id) VALUES
  (1, 1, 0, 'originals/a.jpg', NULL, 'image/jpeg', 100, 200, 1),
  (2, 1, 1, 'originals/b.jpg', NULL, 'image/jpeg', NULL, 400, 2),
  (3, 1, 2, 'outputs/a.jpg', 'thumbs/a.jpg', 'image/jpeg', NULL, 800, 1);
INSERT INTO photo_set (photo_set_id, root_media_asset_id, cover_media_asset_id, created_at, last_activity_at) VALUES
  (1, 1, 3, 300, 900),
  (2, 2, 2, 500, 1000),
  (3, NULL, NULL, 600, 1100);
""")
set_dao = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/PhotoSetDao.kt")
moments_query = re.search(r'fun observeMoments\(\).*?"""(.*?)"""', set_dao, re.S)
if not moments_query:
    fail("cannot find the moments query in PhotoSetDao.kt")
moments = sorted(fresh.execute(moments_query.group(1)).fetchall())
expected = [(1, 800, 'thumbs/a.jpg'), (2, 400, 'originals/b.jpg'), (3, 600, None)]
if moments != expected:
    fail(f"moments must use the newest image in each set and survive a deleted root: {moments}")

media_dao = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/MediaAssetDao.kt")
latest_photo_query = re.search(r'fun observeMomentPhotos\(\).*?"""(.*?)"""', media_dao, re.S)
if not latest_photo_query:
    fail("cannot find the latest-photo-per-set query in MediaAssetDao.kt")
latest_photo_sql = latest_photo_query.group(1).replace("$assetCols", media_cols)
latest_photos = [(row[0], row[13], row[14]) for row in fresh.execute(latest_photo_sql, (1,)).fetchall()]
if latest_photos != [(3, 1, 800), (2, 2, 400)]:
    fail(f"moments must show each set's newest image, including generated images: {latest_photos}")
if "base_camera_profile_id" in columns(fresh)["camera_profile"]:
    fail("camera_profile must not store a base camera relationship")

fresh.executescript("""
INSERT INTO media_asset (media_asset_id, media_kind, origin_kind, storage_path, mime_type, captured_at, created_at) VALUES
  (4, 2, 0, 'videos/a.mp4', 'video/mp4', 500, 500),
  (5, 3, 0, 'gifs/a.gif', 'image/gif', 600, 600),
  (6, 1, 2, 'outputs/root.jpg', 'image/jpeg', 700, 700);
INSERT INTO photo_set (photo_set_id, root_media_asset_id, cover_media_asset_id, created_at, last_activity_at) VALUES
  (4, 4, 4, 500, 500),
  (5, 5, 5, 600, 600),
  (6, 6, 6, 700, 700);
""")

asset_dao = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/MediaAssetDao.kt")
original_query = re.search(r'fun observeOriginalPhotos\(\).*?"""(.*?)"""', asset_dao, re.S)
if not original_query:
    fail("cannot find the original-photo query in MediaAssetDao.kt")
asset_sql = original_query.group(1).replace("$assetCols", media_cols)
original_photos = [(row[0], row[13], row[14]) for row in fresh.execute(asset_sql, (1, 0, 1)).fetchall()]
expected_originals = [(2, 2, 400), (1, 1, 100)]
if original_photos != expected_originals:
    fail(f"original-photo query returned unexpected roots: {original_photos}")

# v6: camera_asset table (generated assets), its CHECK/unique constraints, and the orphan-safe
# deleteUnused cleanup query from CameraAssetDao.kt.
if "camera_asset" not in columns(fresh):
    fail("schema.sql must create camera_asset for v6")
try:
    fresh.execute(
        "INSERT INTO camera_asset (asset_kind, storage_path, width, height, description, adapter_key) "
        "VALUES (9, 'assets/bad.png', 10, 10, 'd', 'mock')"
    )
    fail("asset_kind must only accept 0, 1, 2 or 3")
except sqlite3.IntegrityError:
    pass
fresh.execute(
    "INSERT INTO camera_asset (asset_kind, storage_path, width, height, description, adapter_key) "
    "VALUES (3, 'assets/reference.png', 10, 10, 'AI reference image', 'bundled')"
)
fresh.execute(
    "INSERT INTO camera_asset (asset_kind, storage_path, width, height, description, adapter_key) "
    "VALUES (0, 'assets/dup.png', 10, 10, 'd', 'mock')"
)
try:
    fresh.execute(
        "INSERT INTO camera_asset (asset_kind, storage_path, width, height, description, adapter_key) "
        "VALUES (1, 'assets/dup.png', 20, 20, 'd2', 'mock')"
    )
    fail("camera_asset.storage_path must be unique")
except sqlite3.IntegrityError:
    pass
fresh.execute("DELETE FROM camera_asset")
fresh.commit()

camera_asset_dao = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/CameraAssetDao.kt")
delete_unused_query = re.search(r'fun deleteUnused\(cutoffMs: Long\): List<String> = db\.write.*?"""(.*?)"""', camera_asset_dao, re.S)
if not delete_unused_query:
    fail("cannot find the deleteUnused query in CameraAssetDao.kt")

NOW = 100_000_000
DAY_MS = 86_400_000
STALE = NOW - 2 * DAY_MS
fresh.executescript(f"""
INSERT INTO creative_work (creative_work_id, work_kind, status, camera_config_snapshot_json, created_at) VALUES
  (100, 1, 1, '{{"assetId":1}}', {NOW}),
  (101, 1, 2, '{{"assetId":2}}', {NOW});
INSERT INTO camera_asset (camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key, created_at) VALUES
  (1, NULL, 'draft-a', 0, 'assets/kept-processing.png', 10, 10, 'd', 'mock', {STALE}),
  (2, NULL, 'draft-b', 0, 'assets/deleted-completed-ref.png', 10, 10, 'd', 'mock', {STALE}),
  (3, NULL, 'draft-c', 0, 'assets/kept-new-draft.png', 10, 10, 'd', 'mock', {NOW}),
  (4, NULL, 'draft-d', 0, 'assets/deleted-stale-draft.png', 10, 10, 'd', 'mock', {STALE}),
  (5, 1, NULL, 0, 'assets/kept-on-camera.png', 10, 10, 'd', 'mock', {STALE});
""")
fresh.commit()
cutoff = NOW - DAY_MS
deleted = sorted(r[0] for r in fresh.execute(delete_unused_query.group(1), (cutoff,)).fetchall())
expected_deleted = sorted(["assets/deleted-completed-ref.png", "assets/deleted-stale-draft.png"])
if deleted != expected_deleted:
    fail(f"deleteUnused must remove only assets not referenced by a processing/failed work: {deleted}")
remaining = sorted(r[0] for r in fresh.execute("SELECT storage_path FROM camera_asset").fetchall())
expected_remaining = sorted(["assets/kept-processing.png", "assets/kept-new-draft.png", "assets/kept-on-camera.png"])
if remaining != expected_remaining:
    fail(f"deleteUnused left unexpected rows: {remaining}")
fresh.execute("DELETE FROM camera_asset")
fresh.execute("DELETE FROM creative_work WHERE creative_work_id IN (100, 101)")
fresh.commit()

print(f"OK: schema v{CURRENT} and migrations agree")
