"""Checks docs/database/schema.sql and the Kotlin migrations against each other.

1. Builds a fresh database from schema.sql and checks user_version / official albums.
2. Builds a v2 database from fixtures/schema_v2.sql, inserts representative data, runs every
   migration step parsed from Migrations.kt, and checks the photo-set backfill.
3. Compares table columns of the migrated and the fresh database.
Run from the repository root: python docs/database/verify_migrations.py
"""
import io
import re
import sqlite3
import sys

ROOT = "."
MIGRATIONS = f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt"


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


fresh = sqlite3.connect(":memory:")
fresh.executescript(read(f"{ROOT}/docs/database/schema.sql"))
if fresh.execute("PRAGMA user_version").fetchone()[0] != 3:
    fail("schema.sql must end at user_version 3")
keys = [r[0] for r in fresh.execute("SELECT album_key FROM album WHERE album_origin = 0 ORDER BY album_id")]
if keys != ["stickers", "grids", "loops", "toon", "anime", "y2k", "cyber", "film", "pixel"]:
    fail(f"official albums: {keys}")
styles = dict(fresh.execute("SELECT profile_key, style_key FROM camera_profile"))
if styles != {"native": None, "cutout": "stickers", "nine-grid": "grids", "gif": "loops"}:
    fail(f"style keys: {styles}")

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
steps = migration_steps()
version = old.execute("PRAGMA user_version").fetchone()[0]
old.execute("BEGIN IMMEDIATE")
while version < 3:
    if version not in steps:
        fail(f"no migration step for version {version}")
    for s in steps[version]:
        old.execute(s)
    version += 1
    old.execute(f"PRAGMA user_version = {version}")
old.execute("COMMIT")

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
    fail(f"official album members: {members}")

if columns(old) != columns(fresh):
    fail(f"column mismatch:\nmigrated={columns(old)}\nfresh={columns(fresh)}")
print("OK: schema v3 and migrations agree")
