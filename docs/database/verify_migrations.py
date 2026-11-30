"""Checks docs/database/schema.sql and the Kotlin migrations against each other.

1. Builds a fresh database from schema.sql and checks user_version, albums and the unique index.
2. Builds a v2 database from fixtures/schema_v2.sql, inserts representative data, runs the
   v2 -> v3 step and checks the photo-set backfill.
3. Adds user albums to that v3 database, runs the v3 -> v4 step and checks album membership.
4. Runs the v4 -> v5 step and checks the camera unlock flag, the shared camera order and the camera queries.
5. Compares table columns of the migrated and the fresh database.
6. Runs the moments query against captured, imported, and deleted-root fixtures.
7. Runs the original-photo query against camera, picker, generated, video, and GIF fixtures.
8. Checks the v6 camera_asset table (asset_kind CHECK, unique storage_path) and runs the real
   deleteUnused SQL from CameraAssetDao.kt against processing/failed/completed references, fresh
   and stale drafts, and a camera-attached asset.
Run from the repository root: python docs/database/verify_migrations.py
"""
import io
import re
import sqlite3
import sys

ROOT = "."
MIGRATIONS = f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt"
CURRENT = 6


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
migrate(old, CURRENT)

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

if one("SELECT COUNT(*) FROM camera_profile WHERE is_unlocked = 1") != one("SELECT COUNT(*) FROM camera_profile"):
    fail("every camera must stay unlocked after the v5 step")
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
fresh.execute(
    "INSERT INTO camera_profile (profile_key, profile_origin, camera_kind, name, base_camera_profile_id, sort_order) "
    "VALUES ('custom-b', 1, 1, 'B', 1, 25)"
)


def camera_keys(template):
    sql = template.replace("$CAMERA_PROFILE_COLS", camera_cols.group(1))
    return [r[1] for r in fresh.execute(sql).fetchall()]


if camera_keys(enabled_query.group(1)) != ["nine-grid", "native", "custom-b"]:
    fail("the dial must list unlocked, applied cameras in the shared sort_order")
if camera_keys(all_query.group(1)) != ["nine-grid", "native", "cutout", "custom-b", "gif"]:
    fail("the manager must list every camera in the shared sort_order")

# CameraDeleteSql, the statements CameraProfileDao.deleteCustom runs: unlink works, then delete
# the camera. A built-in camera must stay untouched, and reusing its freed rowid must not pull
# old works back onto the new camera.
def fresh_one(sql, *args):
    return fresh.execute(sql, args).fetchone()[0]


delete_sql_src = read(f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/dao/CameraDeleteSql.kt")
unlink_works = re.search(r'UNLINK_WORKS = "([^"]+)"', delete_sql_src)
delete_custom = re.search(r'DELETE_CUSTOM = "([^"]+)"', delete_sql_src)
detach_assets = re.search(r'DETACH_ASSETS = "([^"]+)"', delete_sql_src)
if not unlink_works or not delete_custom or not detach_assets:
    fail("cannot find CameraDeleteSql constants in CameraDeleteSql.kt")
fresh.execute(
    "INSERT INTO camera_profile (profile_key, profile_origin, camera_kind, name, base_camera_profile_id, sort_order) "
    "VALUES ('custom-c', 1, 1, 'C', 1, 35)"
)
custom_c_id = fresh_one("SELECT last_insert_rowid()")
fresh.executescript(
    f"""
    INSERT INTO creative_work (creative_work_id, work_kind, status, camera_profile_id, created_at) VALUES
      (100, 0, 2, {custom_c_id}, 9000), (101, 0, 2, {custom_c_id}, 9100);
    """
)
fresh.execute(
    "INSERT INTO camera_asset (camera_asset_id, camera_profile_id, draft_key, asset_kind, storage_path, width, height, description, adapter_key) "
    "VALUES (900, ?, 'draft-x', 0, 'assets/deleted-camera.png', 8, 8, 'bg', 'procedural')",
    (custom_c_id,),
)
fresh.execute(detach_assets.group(1), (custom_c_id,))
if fresh_one("SELECT COUNT(*) FROM camera_asset WHERE camera_asset_id = 900 AND camera_profile_id IS NULL AND draft_key IS NULL") != 1:
    fail("DETACH_ASSETS must clear camera_profile_id and draft_key of the deleted camera's assets")
fresh.execute("DELETE FROM camera_asset WHERE camera_asset_id = 900")
fresh.execute(unlink_works.group(1), (custom_c_id,))
if fresh_one("SELECT COUNT(*) FROM creative_work WHERE creative_work_id IN (100, 101) AND camera_profile_id IS NULL") != 2:
    fail("UNLINK_WORKS must null out camera_profile_id on every work pointing at the deleted camera")
fresh.execute(delete_custom.group(1), (custom_c_id,))
if fresh_one("SELECT COUNT(*) FROM camera_profile WHERE camera_profile_id = ?", custom_c_id) != 0:
    fail("DELETE_CUSTOM must remove the camera row")
fresh.execute(
    "INSERT INTO camera_profile (profile_key, profile_origin, camera_kind, name, base_camera_profile_id, sort_order) "
    "VALUES ('custom-d', 1, 1, 'D', 1, 36)"
)
custom_d_id = fresh_one("SELECT last_insert_rowid()")
if custom_d_id != custom_c_id:
    fail(f"this scenario expects the deleted camera's rowid ({custom_c_id}) to be reused, got {custom_d_id}")
if fresh_one("SELECT COUNT(*) FROM creative_work WHERE creative_work_id IN (100, 101) AND camera_profile_id IS NOT NULL") != 0:
    fail("a new camera reusing a deleted camera's rowid must not inherit its old works")
if fresh.execute(delete_custom.group(1), (1,)).rowcount != 0:
    fail("DELETE_CUSTOM must affect 0 rows for a built-in camera id")
if fresh_one("SELECT COUNT(*) FROM camera_profile WHERE camera_profile_id = 1") != 1:
    fail("a built-in camera must survive DELETE_CUSTOM")
fresh.execute("DELETE FROM creative_work WHERE creative_work_id IN (100, 101)")

fresh.executescript("""
INSERT INTO media_asset (media_asset_id, media_kind, origin_kind, storage_path, thumbnail_path, mime_type, captured_at, created_at) VALUES
  (1, 1, 0, 'originals/a.jpg', NULL, 'image/jpeg', 100, 200),
  (2, 1, 1, 'originals/b.jpg', NULL, 'image/jpeg', NULL, 400),
  (3, 1, 2, 'outputs/a.jpg', 'thumbs/a.jpg', 'image/jpeg', NULL, 800);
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
expected = [(1, 100, 'thumbs/a.jpg'), (2, 400, 'originals/b.jpg'), (3, 600, None)]
if moments != expected:
    fail(f"moments must use original capture/import time and survive a deleted root: {moments}")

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
    fail("asset_kind must only accept 0, 1 or 2")
except sqlite3.IntegrityError:
    pass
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
