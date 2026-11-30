# Album-First Gallery (Sub-project B) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the gallery home with an album-first screen (All, Recent, user albums), add an album page with multi-select move/share/delete, enforce one album per photo set (schema v4), and tone down the neon look through semantic palette tokens.

**Architecture:** Schema v4 drops the official style albums and makes `album_photo_set.photo_set_id` unique. The data layer gains `AlbumRef` (All/Recent/User), `AlbumSummary` (covers + count) and set-level move/delete/share operations; the old `Album` model and official-album code are removed. UI: `GalleryScreen` lists album cards, `AlbumScreen` lists the album's photo-set cards and owns the multi-select state; colours come from a `LumaPalette` token set so sub-project C can swap themes.

**Tech Stack:** Kotlin 2.4.10, Jetpack Compose (material3), AndroidX bundled SQLite (STRICT), JUnit 4, Python 3 (`sqlite3`, SQLite ≥ 3.35 for `DROP COLUMN`).

**Spec:** `docs/superpowers/specs/2026-11-28-gallery-albums-v2-design.md`

**Deviations from the spec (ruled):**
- Spec §5 keeps an `Album(id, name, setCount)` model. Nothing needs it once `AlbumSummary` exists (the move sheet lists `AlbumSummary` rows whose `ref` is `AlbumRef.User`), so `Album`, its mapper and `observeAlbums()` are deleted instead.
- `PhotoSetSummary` gains `albumId: Long?` so the move sheet can show "Remove from album" only when a selected set is filed (spec §6.2).

## Global Constraints

- SQLite 3.37+ `STRICT` tables, UTC epoch-millisecond timestamps, no SQL `FOREIGN KEY`; editing `docs/database/schema.sql` requires bumping `PRAGMA user_version` and adding the matching step + `CURRENT_VERSION` in `core/database/.../migration/Migrations.kt`.
- New schema version: `PRAGMA user_version = 4`.
- "All" and "Recent" are virtual (not stored). Recent = photo sets whose `last_activity_at` is within the last 7 days (`RecentWindow.DAYS = 7`).
- A photo set belongs to at most one user album (unique index on `album_photo_set.photo_set_id`); "move" = leave the old album, join the new one; deleting an album never deletes its sets.
- Album names: 1–18 characters after trim (`Limits.ALBUM_NAME_MAX = 18`, validated in `AlbumRepository`).
- Module rules: `:feature:*` depend only on `:core:*`/`:service:*`, never on each other; `:core:*` never depends on `:feature:*`/`:service:*`; navigation lives in `:app`.
- One model/DAO/repository per file, grouped by domain subpackage; no aggregate files.
- i18n: no user-facing literals in Kotlin; English in `res/values/strings.xml`, Chinese in `res/values-zh/strings.xml`; core layers throw `LumaException(LumaError.X)`.
- Palette limits: `PaperPalette.backgroundTint` alpha ≤ 0.12, `PaperPalette.spot` alpha ≤ 0.15; the gallery home, album page and set page take colours only from `LocalLumaPalette` (no `LumaColors.Pop*` for backgrounds, gradient titles or large shadows; stickers and small badges keep their bright colours).
- Commit messages use Conventional Commits with the trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.

## Review Focus

- A v3 database where one photo set sits in two user albums: after migration the set stays only in the album with the newest `added_at` (ties: higher `album_id`), and the unique index rejects a second membership (Task 1 verifier).
- `AlbumRef.parse` of a malformed navigation argument (`""`, `"0"`, `"-3"`, `"abc"`, `"recent "`) never crashes and falls back to All; Recent's boundary is exactly 7 days (Task 2 unit tests).
- Moving or deleting the last set out of the album being viewed: the album page shows its empty state and stays open; deleting the album being viewed closes the page exactly once (Tasks 4–5, device).
- Multi-select delete where one set fails: the others are still deleted, the selection clears, and the toast reports how many failed (Task 5: `deleteSets` returns the failure count; device).
- Sharing a selection in which some sets have no cover (only a failed work): those sets are skipped; if none has a cover the user sees "Nothing to share yet" instead of an empty chooser (Task 5, device).

---

## File Map

| Area | Create | Modify | Delete |
|---|---|---|---|
| Schema | — | `docs/database/schema.sql`, `database-design.md`, `verify_migrations.py`, `core/database/.../migration/Migrations.kt`, `core/database/.../dao/CreativeWorkDao.kt` | — |
| Domain | `core/model/.../album/{AlbumRef,AlbumSummary,RecentWindow}.kt`, `core/model/.../media/ShareMime.kt` + tests | `core/model/.../photoset/PhotoSetSummary.kt` | `album/{Album,OfficialAlbumKey}.kt` (Task 4) |
| Data | `core/database/.../dao/SqlColumns.kt` | `AlbumDao`, `PhotoSetDao`, `AlbumRepository`, `PhotoSetRepository`, `WorkRepository` | `mapper/AlbumMapper.kt` (Task 4) |
| Design system | `core/designsystem/.../LumaPalette.kt` + test | `Color.kt` (Task 4 cleanup) | — |
| Shared UI | — | `core/ui/.../AlbumText.kt`, `core/ui/src/main/res/values*/strings.xml` | — |
| Gallery | `home/AlbumCard.kt`, `album/{AlbumScreen,AlbumViewModel,MoveSheet,DeleteSetsDialog}.kt` | `GalleryScreen.kt`, `GalleryViewModel.kt`, `home/PhotoSetCard.kt`, `set/PhotoSetScreen.kt`, `set/ItemPage.kt`, strings | `home/AlbumRow.kt`, `home/SetActionsSheet.kt` |
| App | — | `app/.../LumaNavHost.kt` | — |
| Docs | — | `README.md`, `docs/develop/plan/android-implementation-guide.md` | — |

Paths below abbreviate `src/main/kotlin/com/luma/<module path>` as `…`. Full roots: `core/model/src/main/kotlin/com/luma/core/model/`, `core/database/src/main/kotlin/com/luma/core/database/`, `core/data/src/main/kotlin/com/luma/core/data/`, `core/designsystem/src/main/kotlin/com/luma/core/designsystem/`, `core/ui/src/main/kotlin/com/luma/core/ui/`, `feature/gallery/src/main/kotlin/com/luma/feature/gallery/`, `app/src/main/kotlin/com/luma/app/`.

Build/test commands (PowerShell, repo root):
- Unit tests: `.\gradlew.bat :core:model:test :core:common:test :core:image:testDebugUnitTest :core:designsystem:testDebugUnitTest :core:sensor:testDebugUnitTest --console=plain`
- App build + install: `.\gradlew.bat installDebug --console=plain`
- Migration check: `python docs/database/verify_migrations.py`

---

### Task 1: Schema v4 — drop official albums, one album per set

**Files:**
- Modify: `docs/database/verify_migrations.py` (full replacement below)
- Modify: `docs/database/schema.sql`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/dao/CreativeWorkDao.kt`
- Modify: `docs/database/database-design.md`

**Interfaces:**
- Produces: a database at `user_version = 4` with no official albums (rows with `album_origin = 0` are gone and never seeded), unique index `idx_album_photo_set_one` on `album_photo_set (photo_set_id)`, and no `camera_profile.style_key` column. `CreativeWorkDao.complete` no longer touches albums.

- [ ] **Step 1: Replace the verifier (it must fail until schema v4 exists)**

`docs/database/verify_migrations.py` (whole file):

```python
"""Checks docs/database/schema.sql and the Kotlin migrations against each other.

1. Builds a fresh database from schema.sql and checks user_version, albums and the unique index.
2. Builds a v2 database from fixtures/schema_v2.sql, inserts representative data, runs the
   v2 -> v3 step and checks the photo-set backfill.
3. Adds user albums to that v3 database, runs the v3 -> v4 step and checks album membership.
4. Compares table columns of the migrated and the fresh database.
Run from the repository root: python docs/database/verify_migrations.py
"""
import io
import re
import sqlite3
import sys

ROOT = "."
MIGRATIONS = f"{ROOT}/core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt"
CURRENT = 4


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

if columns(old) != columns(fresh):
    fail(f"column mismatch:\nmigrated={columns(old)}\nfresh={columns(fresh)}")
print(f"OK: schema v{CURRENT} and migrations agree")
```

- [ ] **Step 2: Run the verifier to confirm it fails**

Run: `python docs/database/verify_migrations.py`
Expected: `FAIL: schema.sql must end at user_version 4`

- [ ] **Step 3: Update `docs/database/schema.sql`**

Four exact edits.

(a) In `camera_profile`, delete these two lines (the line after them, `-- User-created profiles must retain…`, stays):

```
  -- Official album key that results of this camera are filed under; NULL = none.
  style_key TEXT,
```

(b) Replace the head of the `album` table:

old:
```
-- album: official style albums (names/icons come from app resources) and user albums.
CREATE TABLE album (
  -- Stable local identifier for one album.
  album_id INTEGER PRIMARY KEY,
  -- Official albums only, e.g. 'stickers'.
  album_key TEXT UNIQUE,
  -- Album owner: 0=official; 1=user-created.
  album_origin INTEGER NOT NULL CHECK (album_origin IN (0, 1)),
  -- User albums only; official names are localized by the app.
  name TEXT,
```
new:
```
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
```

(c) The membership table and its index:

old:
```
-- album_photo_set: which sets are in which album.
```
new:
```
-- album_photo_set: the user album a set is filed in; a set belongs to at most one album.
```
and

old:
```
-- Album memberships of one set (set deletion, long-press menu).
CREATE INDEX idx_album_photo_set_set
  ON album_photo_set (photo_set_id);
```
new:
```
-- One album per set; also locates a set's album.
CREATE UNIQUE INDEX idx_album_photo_set_one
  ON album_photo_set (photo_set_id);
```

(d) Built-in profile seed and the end of the file:

old:
```
  base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled, style_key
) VALUES
  (1, 'native', 0, 0, '原生相机', '拍摄并保存普通照片', NULL, NULL, '{}', NULL, 10, 1, NULL),
  (3, 'cutout', 0, 2, '抠图', '拍摄人像并自动抠出透明背景', NULL, NULL, '{"preset":"cutout"}', NULL, 20, 1, 'stickers'),
  (4, 'nine-grid', 0, 4, '朋友圈九宫格', '将照片切分为九张图片', NULL, NULL, '{"rows":3,"columns":3}', NULL, 30, 1, 'grids'),
  (5, 'gif', 0, 3, 'GIF 动图', '连续捕捉并生成循环动图', NULL, NULL, '{"format":"image/gif","loop":true}', NULL, 40, 1, 'loops');

-- Official style albums; empty ones are hidden by the app.
INSERT INTO album (album_id, album_key, album_origin, sort_order) VALUES
  (1, 'stickers', 0, 10), (2, 'grids', 0, 20), (3, 'loops', 0, 30),
  (4, 'toon', 0, 40), (5, 'anime', 0, 50), (6, 'y2k', 0, 60),
  (7, 'cyber', 0, 70), (8, 'film', 0, 80), (9, 'pixel', 0, 90);

PRAGMA user_version = 3;
```
new:
```
  base_camera_profile_id, prompt, config_json, preview_ref, sort_order, is_enabled
) VALUES
  (1, 'native', 0, 0, '原生相机', '拍摄并保存普通照片', NULL, NULL, '{}', NULL, 10, 1),
  (3, 'cutout', 0, 2, '抠图', '拍摄人像并自动抠出透明背景', NULL, NULL, '{"preset":"cutout"}', NULL, 20, 1),
  (4, 'nine-grid', 0, 4, '朋友圈九宫格', '将照片切分为九张图片', NULL, NULL, '{"rows":3,"columns":3}', NULL, 30, 1),
  (5, 'gif', 0, 3, 'GIF 动图', '连续捕捉并生成循环动图', NULL, NULL, '{"format":"image/gif","loop":true}', NULL, 40, 1);

PRAGMA user_version = 4;
```

- [ ] **Step 4: Add the v3 → v4 migration step**

In `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt` change `const val CURRENT_VERSION = 3L` to `const val CURRENT_VERSION = 4L`, and add the new step after the `2L` step. Replace

```
               GROUP BY a.album_id, w.photo_set_id""",
        ),
    )
}
```
with

```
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
    )
}
```

(Do not put a `"` inside a `//` comment: the verifier's regex reads the step body.)

- [ ] **Step 5: Stop filing results into official albums**

`core/database/src/main/kotlin/com/luma/core/database/dao/CreativeWorkDao.kt`, `complete`: replace the KDoc lines

```
     * Replaces the outputs, marks the work completed, files the outputs into the work's set,
     * bumps the set to the top and adds it to the camera's official album, all in one transaction.
```
with

```
     * Replaces the outputs, marks the work completed, files the outputs into the work's set and
     * bumps the set to the top, all in one transaction.
```
and delete this statement (keep the `c.touchSet(setId)` line above and `c.refreshSet(setId)` below it):

```
        c.run(
            """INSERT OR IGNORE INTO album_photo_set (album_id, photo_set_id, added_at)
               SELECT a.album_id, w.photo_set_id, $NOW_SQL FROM creative_work w
               JOIN camera_profile p ON p.camera_profile_id = w.camera_profile_id
               JOIN album a ON a.album_key = p.style_key
               WHERE w.creative_work_id = ?""",
            listOf(workId),
        )
```
If `NOW_SQL` becomes unused in the file, drop its import.

- [ ] **Step 6: Document v4**

In `docs/database/database-design.md`: in the `album` / `album_photo_set` descriptions and the `PRAGMA user_version` note, state the v4 rules; next to the existing v2→v3 migration note add this paragraph:

```
v3 → v4：删除官方风格相册（`album_origin = 0`）及其成员关系；同一照片集出现在多个自建相册时，只保留 `added_at` 最新的一条（相同则保留 `album_id` 较大者）；`idx_album_photo_set_set` 换成唯一索引 `idx_album_photo_set_one`，保证一个照片集最多属于一个相册；删除 `camera_profile.style_key`。图库里的“全部”和“最近”是虚拟相册，不入库。
```

- [ ] **Step 7: Verify**

Run: `python docs/database/verify_migrations.py` → `OK: schema v4 and migrations agree`
Run: `sqlite3 :memory: ".read docs/database/schema.sql" "PRAGMA user_version;" "SELECT count(*) FROM album;"` → `4` and `0` (skip if `sqlite3` is not installed; the verifier already loads the file).
Run: `.\gradlew.bat :core:database:compileDebugKotlin assembleDebug --console=plain` → `BUILD SUCCESSFUL`.

- [ ] **Step 8: Commit**

```powershell
git add docs/database core/database
git commit -m "feat(db): schema v4 without official albums, one album per photo set" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 2: Album domain types and data layer (additive)

**Files:**
- Create: `core/model/…/album/AlbumRef.kt`, `AlbumSummary.kt`, `RecentWindow.kt`; `core/model/…/media/ShareMime.kt`
- Create: `core/database/…/dao/SqlColumns.kt`
- Modify: `core/model/…/photoset/PhotoSetSummary.kt`, `core/database/…/dao/AlbumDao.kt`, `PhotoSetDao.kt`, `core/data/…/repository/AlbumRepository.kt`, `PhotoSetRepository.kt`, `WorkRepository.kt`
- Test: `core/model/src/test/kotlin/com/luma/core/model/album/AlbumRefTest.kt`, `RecentWindowTest.kt`, `core/model/src/test/kotlin/com/luma/core/model/media/ShareMimeTest.kt`

**Interfaces:**
- Consumes: Task 1 schema (`album_photo_set` unique on `photo_set_id`).
- Produces (all additive; the old `Album`, `observeAlbums`, `addSet`, `removeSet`, `observeSummaries(Long?)` keep working until Task 4):
  - `sealed interface AlbumRef { All; Recent; User(id: Long); fun routeArg(): String; companion fun parse(arg: String?): AlbumRef }`
  - `object RecentWindow { DAYS = 7; fun cutoff(nowMs: Long): Long; fun contains(nowMs: Long, activityMs: Long): Boolean }`
  - `data class AlbumSummary(ref: AlbumRef, name: String?, count: Int, covers: List<MediaAsset>)`
  - `PhotoSetSummary(…, albumId: Long? = null)`
  - `object ShareMime { fun of(mimeTypes: List<String>): String }`
  - `AlbumDao.observeSummaries(): Flow<List<AlbumSummary>>` (All, Recent, then user albums by `sort_order`), `AlbumDao.moveSets(setIds: Set<Long>, albumId: Long?)`
  - `PhotoSetDao.observeSummaries(ref: AlbumRef): Flow<List<PhotoSetSummary>>`, `PhotoSetDao.coverAssets(ids: Set<Long>): List<MediaAsset>`
  - `AlbumRepository.observeSummaries(): Flow<List<AlbumSummary>>`, `moveSets(setIds: Set<Long>, albumId: Long?): LumaResult<Unit>`, `delete(albumId: Long): LumaResult<Unit>` (was `Unit`)
  - `PhotoSetRepository.observeSummaries(ref: AlbumRef)`, `deleteSets(ids: Set<Long>): Int` (number that failed), `coversForShare(ids: Set<Long>): List<MediaAsset>`

- [ ] **Step 1: Write the failing tests**

`core/model/src/test/kotlin/com/luma/core/model/album/AlbumRefTest.kt`:

```kotlin
package com.luma.core.model.album

import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumRefTest {
    @Test
    fun routeArgsRoundTrip() {
        for (ref in listOf(AlbumRef.All, AlbumRef.Recent, AlbumRef.User(42))) {
            assertEquals(ref, AlbumRef.parse(ref.routeArg()))
        }
    }

    @Test
    fun malformedArgumentsFallBackToAll() {
        for (arg in listOf(null, "", "0", "-3", "abc", "recent ", " 5", "1.5", "9223372036854775808")) {
            assertEquals("arg=$arg", AlbumRef.All, AlbumRef.parse(arg))
        }
    }

    @Test
    fun numericArgumentIsAUserAlbum() {
        assertEquals(AlbumRef.User(7), AlbumRef.parse("7"))
    }
}
```

`core/model/src/test/kotlin/com/luma/core/model/album/RecentWindowTest.kt`:

```kotlin
package com.luma.core.model.album

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentWindowTest {
    private val day = 86_400_000L
    private val now = 10_000_000_000L

    @Test
    fun windowIsSevenDays() = assertEquals(now - 7 * day, RecentWindow.cutoff(now))

    @Test
    fun exactlySevenDaysAgoIsStillRecent() = assertTrue(RecentWindow.contains(now, now - 7 * day))

    @Test
    fun oneMillisecondOlderIsNot() = assertFalse(RecentWindow.contains(now, now - 7 * day - 1))

    @Test
    fun futureActivityIsRecent() = assertTrue(RecentWindow.contains(now, now + 5))
}
```

`core/model/src/test/kotlin/com/luma/core/model/media/ShareMimeTest.kt`:

```kotlin
package com.luma.core.model.media

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareMimeTest {
    @Test
    fun emptyDefaultsToImages() = assertEquals("image/*", ShareMime.of(emptyList()))

    @Test
    fun singleTypeIsKept() = assertEquals("image/gif", ShareMime.of(listOf("image/gif", "image/gif")))

    @Test
    fun sameFamilyBecomesWildcard() = assertEquals("image/*", ShareMime.of(listOf("image/jpeg", "image/png", "image/gif")))

    @Test
    fun mixedFamiliesShareAnything() = assertEquals("*/*", ShareMime.of(listOf("image/jpeg", "video/mp4")))
}
```

- [ ] **Step 2: Run them to see the failure**

Run: `.\gradlew.bat :core:model:test --console=plain`
Expected: FAIL (`Unresolved reference 'AlbumRef'` / `RecentWindow` / `ShareMime`).

- [ ] **Step 3: Domain types**

`core/model/…/album/AlbumRef.kt`:

```kotlin
package com.luma.core.model.album

/** Which photo sets the gallery shows: everything, the recently active ones, or one user album. */
sealed interface AlbumRef {
    data object All : AlbumRef
    data object Recent : AlbumRef
    data class User(val id: Long) : AlbumRef

    /** Navigation argument: "all", "recent" or the album id. */
    fun routeArg(): String = when (this) {
        All -> "all"
        Recent -> "recent"
        is User -> id.toString()
    }

    companion object {
        /** Unknown or malformed input falls back to [All]. */
        fun parse(arg: String?): AlbumRef = when (arg) {
            null, "all" -> All
            "recent" -> Recent
            else -> arg.toLongOrNull()?.takeIf { it > 0 }?.let(::User) ?: All
        }
    }
}
```

`core/model/…/album/RecentWindow.kt`:

```kotlin
package com.luma.core.model.album

/** The "Recent" album: sets with activity in the last [DAYS] days. */
object RecentWindow {
    const val DAYS = 7
    private const val DAY_MS = 86_400_000L

    fun cutoff(nowMs: Long): Long = nowMs - DAYS * DAY_MS

    fun contains(nowMs: Long, activityMs: Long): Boolean = activityMs >= cutoff(nowMs)
}
```

`core/model/…/album/AlbumSummary.kt`:

```kotlin
package com.luma.core.model.album

import com.luma.core.model.media.MediaAsset

/** What an album card needs: its identity, how many sets it holds and up to three covers (newest first). */
data class AlbumSummary(
    val ref: AlbumRef,
    /** The album name for [AlbumRef.User]; null for All and Recent (the UI localizes those). */
    val name: String?,
    val count: Int,
    val covers: List<MediaAsset>,
)
```

`core/model/…/media/ShareMime.kt`:

```kotlin
package com.luma.core.model.media

/** MIME type for a share intent carrying files of the given types. */
object ShareMime {
    fun of(mimeTypes: List<String>): String {
        val distinct = mimeTypes.distinct()
        return when {
            distinct.isEmpty() -> "image/*"
            distinct.size == 1 -> distinct[0]
            distinct.map { it.substringBefore('/') }.distinct().size == 1 -> distinct[0].substringBefore('/') + "/*"
            else -> "*/*"
        }
    }
}
```

`core/model/…/photoset/PhotoSetSummary.kt`: replace

```
    val unseen: Boolean,
    val latest: PhotoSetItem?,
)
```
with

```
    val unseen: Boolean,
    val latest: PhotoSetItem?,
    /** Id of the user album the set is filed in; null = not filed. Filled in by the DAO. */
    val albumId: Long? = null,
)
```

- [ ] **Step 4: Run the tests (pass)**

Run: `.\gradlew.bat :core:model:test --console=plain` → PASS (new tests + existing).

- [ ] **Step 5: DAO helpers**

`core/database/…/dao/SqlColumns.kt`:

```kotlin
package com.luma.core.database.dao

/** "a, b" -> "s.a, s.b" for a comma-separated column constant such as MEDIA_COLS. */
internal fun aliased(cols: String, alias: String): String = cols.split(", ").joinToString(", ") { "$alias.$it" }
```

`PhotoSetDao.kt`: add imports `com.luma.core.model.album.AlbumRef` and `com.luma.core.model.album.RecentWindow`, then add after `observeItems`:

```kotlin
    /** Sets of [ref], newest activity first, each marked with the album it is filed in. */
    fun observeSummaries(ref: AlbumRef): Flow<List<PhotoSetSummary>> = db.observe { c ->
        val cols = aliased(PHOTO_SET_COLS, "s")
        val order = "ORDER BY s.last_activity_at DESC, s.photo_set_id DESC"
        val sets = when (ref) {
            AlbumRef.All -> c.query("SELECT $cols FROM photo_set s $order") { it.toPhotoSet() }
            AlbumRef.Recent -> c.query(
                "SELECT $cols FROM photo_set s WHERE s.last_activity_at >= ? $order",
                listOf(RecentWindow.cutoff(System.currentTimeMillis())),
            ) { it.toPhotoSet() }
            is AlbumRef.User -> c.query(
                "SELECT $cols FROM photo_set s JOIN album_photo_set m ON m.photo_set_id = s.photo_set_id WHERE m.album_id = ? $order",
                listOf(ref.id),
            ) { it.toPhotoSet() }
        }
        val albumOf = c.query("SELECT photo_set_id, album_id FROM album_photo_set") { it.getLong(0) to it.getLong(1) }.toMap()
        sets.map { PhotoSetItems.summarize(it, c.setItems(it.id)).copy(albumId = albumOf[it.id]) }
    }

    /** Cover asset of each given set, newest activity first; sets without a cover are skipped. */
    suspend fun coverAssets(ids: Set<Long>): List<MediaAsset> {
        if (ids.isEmpty()) return emptyList()
        val marks = ids.joinToString(",") { "?" }
        return db.read { c ->
            c.query(
                "SELECT ${aliased(MEDIA_COLS, "m")} FROM photo_set s JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id " +
                    "WHERE s.photo_set_id IN ($marks) ORDER BY s.last_activity_at DESC, s.photo_set_id DESC",
                ids.toList(),
            ) { it.toMedia() }
        }
    }
```

Also change the existing `observeSummaries(albumId: Long?)` to use `aliased(PHOTO_SET_COLS, "s")` instead of its inline `split(", ").joinToString` (it is deleted in Task 4 anyway; skip if it makes the diff noisy).

`AlbumDao.kt`: add imports `androidx.sqlite.SQLiteConnection`, `com.luma.core.database.mapper.MEDIA_COLS`, `com.luma.core.database.mapper.toMedia`, `com.luma.core.model.album.AlbumRef`, `com.luma.core.model.album.AlbumSummary`, `com.luma.core.model.album.RecentWindow`, `com.luma.core.model.media.MediaAsset`; add these members:

```kotlin
    /** All, Recent, then the user albums in their display order, each with its set count and up to three newest covers. */
    fun observeSummaries(): Flow<List<AlbumSummary>> = db.observe { c ->
        val cutoff = RecentWindow.cutoff(System.currentTimeMillis())
        val all = c.summary(AlbumRef.All, null, "", "")
        val recent = c.summary(AlbumRef.Recent, null, "", "WHERE s.last_activity_at >= ?", listOf(cutoff))
        val users = c.query("SELECT album_id, name FROM album WHERE album_origin = 1 ORDER BY sort_order, album_id") {
            it.getLong(0) to it.getText(1)
        }.map { (id, name) ->
            c.summary(AlbumRef.User(id), name, "JOIN album_photo_set m ON m.photo_set_id = s.photo_set_id", "WHERE m.album_id = ?", listOf(id))
        }
        listOf(all, recent) + users
    }

    /**
     * Files every set in [setIds] into the user album [albumId] (leaving whatever album it was in);
     * a null [albumId] takes the sets out of their album. A missing target album or set is skipped.
     */
    suspend fun moveSets(setIds: Set<Long>, albumId: Long?) = db.write { c ->
        val target = albumId?.takeIf {
            c.scalarLong("SELECT COUNT(*) FROM album WHERE album_id = ? AND album_origin = 1", listOf(it)) > 0
        }
        if (albumId != null && target == null) return@write
        setIds.forEach { id ->
            c.run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(id))
            if (target != null) {
                c.run(
                    """INSERT INTO album_photo_set (album_id, photo_set_id, added_at)
                       SELECT ?, ?, $NOW_SQL WHERE EXISTS (SELECT 1 FROM photo_set WHERE photo_set_id = ?)""",
                    listOf(target, id, id),
                )
            }
        }
    }

    private fun SQLiteConnection.summary(ref: AlbumRef, name: String?, join: String, where: String, args: List<Any?> = emptyList()): AlbumSummary {
        val count = scalarLong("SELECT COUNT(*) FROM photo_set s $join $where", args).toInt()
        val covers: List<MediaAsset> = query(
            "SELECT ${aliased(MEDIA_COLS, "m")} FROM photo_set s $join " +
                "JOIN media_asset m ON m.media_asset_id = s.cover_media_asset_id $where " +
                "ORDER BY s.last_activity_at DESC, s.photo_set_id DESC LIMIT 3",
            args,
        ) { it.toMedia() }
        return AlbumSummary(ref, name, count, covers)
    }
```

- [ ] **Step 6: Repositories**

`AlbumRepository.kt`: add imports `com.luma.core.model.album.AlbumSummary`; add

```kotlin
    fun observeSummaries(): Flow<List<AlbumSummary>> = dao.observeSummaries()
    suspend fun moveSets(setIds: Set<Long>, albumId: Long?): LumaResult<Unit> = runLuma { dao.moveSets(setIds, albumId) }
```

and change `suspend fun delete(albumId: Long) = dao.deleteUser(albumId)` to

```kotlin
    suspend fun delete(albumId: Long): LumaResult<Unit> = runLuma { dao.deleteUser(albumId) }
```

`PhotoSetRepository.kt`: add imports `com.luma.core.model.album.AlbumRef`, `kotlinx.coroutines.NonCancellable`, `kotlin.coroutines.cancellation.CancellationException`; add

```kotlin
    fun observeSummaries(ref: AlbumRef): Flow<List<PhotoSetSummary>> = sets.observeSummaries(ref)

    /**
     * Deletes whole sets (originals, creations, files). One failing set does not stop the others;
     * returns how many failed. Runs to completion even if the caller goes away.
     */
    suspend fun deleteSets(ids: Set<Long>): Int = withContext(Dispatchers.IO + NonCancellable) {
        var failed = 0
        ids.forEach { id ->
            try {
                removeFiles(sets.deleteSet(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
            }
        }
        failed
    }

    /** One image per set to share: its cover. Sets without a cover are skipped. */
    suspend fun coversForShare(ids: Set<Long>): List<MediaAsset> = sets.coverAssets(ids)
```

`WorkRepository.kt`: add `import com.luma.core.model.media.ShareMime` and replace

```kotlin
        exporter.shareIntent(assets.map { media.file(it) }, assets.firstOrNull()?.mimeType ?: "image/*")
```
with

```kotlin
        exporter.shareIntent(assets.map { media.file(it) }, ShareMime.of(assets.map { it.mimeType }))
```

- [ ] **Step 7: Build and test**

Run: `.\gradlew.bat :core:model:test :core:database:compileDebugKotlin :core:data:compileDebugKotlin assembleDebug --console=plain` → `BUILD SUCCESSFUL`, all `core:model` tests pass. (Query behaviour is exercised on the device in Task 6.)

- [ ] **Step 8: Commit**

```powershell
git add core
git commit -m "feat(data): album refs, album summaries, set move/delete/share operations" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 3: Palette tokens and a calmer set screen

**Files:**
- Create: `core/designsystem/…/LumaPalette.kt`
- Test: `core/designsystem/src/test/kotlin/com/luma/core/designsystem/LumaPaletteTest.kt`
- Modify: `feature/gallery/…/set/PhotoSetScreen.kt`, `feature/gallery/…/set/ItemPage.kt`

**Interfaces:**
- Produces: `data class LumaPalette(background, backgroundTint, card, accent, ink, mute, spot, nightTop, nightMid, nightBottom: Color)`, `val PaperPalette: LumaPalette`, `val LocalLumaPalette: ProvidableCompositionLocal<LumaPalette>` (default `PaperPalette`).

- [ ] **Step 1: Write the failing test**

`core/designsystem/src/test/kotlin/com/luma/core/designsystem/LumaPaletteTest.kt`:

```kotlin
package com.luma.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test

class LumaPaletteTest {
    @Test
    fun paperGlowAndShadowStayLow() {
        assertTrue("tint alpha ${PaperPalette.backgroundTint.alpha}", PaperPalette.backgroundTint.alpha <= 0.12f + 0.001f)
        assertTrue("spot alpha ${PaperPalette.spot.alpha}", PaperPalette.spot.alpha <= 0.15f + 0.001f)
    }
}
```

- [ ] **Step 2: Run it (fails)**

Run: `.\gradlew.bat :core:designsystem:testDebugUnitTest --console=plain` → FAIL (`Unresolved reference 'PaperPalette'`).

- [ ] **Step 3: Palette**

`core/designsystem/…/LumaPalette.kt`:

```kotlin
package com.luma.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic colours of the gallery screens; a theme is one instance of this class. */
@Immutable
data class LumaPalette(
    val background: Color,
    /** Soft glow in the top corner of the background; keep the alpha low. */
    val backgroundTint: Color,
    val card: Color,
    val accent: Color,
    val ink: Color,
    val mute: Color,
    /** Shadow colour under cards; keep the alpha low. */
    val spot: Color,
    val nightTop: Color,
    val nightMid: Color,
    val nightBottom: Color,
)

/** Default low-saturation theme. */
val PaperPalette = LumaPalette(
    background = Color(0xFFF7F6FA),
    backgroundTint = Color(0x1EB7A6F2),
    card = Color(0xFFFFFFFF),
    accent = Color(0xFF7A5CF0),
    ink = Color(0xFF1F1B2E),
    mute = Color(0xFF77718A),
    spot = Color(0x265A4BA0),
    nightTop = Color(0xFF241F3D),
    nightMid = Color(0xFF121122),
    nightBottom = Color(0xFF08080F),
)

val LocalLumaPalette = staticCompositionLocalOf { PaperPalette }
```

- [ ] **Step 4: Run the test (passes)**

Run: `.\gradlew.bat :core:designsystem:testDebugUnitTest --console=plain` → PASS.

- [ ] **Step 5: Calm the set screen**

`feature/gallery/…/set/PhotoSetScreen.kt`: add `import com.luma.core.designsystem.LocalLumaPalette`; replace

```kotlin
    val toast = LocalLumaToast.current
```
with

```kotlin
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
```
and replace

```kotlin
                    listOf(LumaColors.NightTop, LumaColors.NightMid, LumaColors.NightBottom),
```
with

```kotlin
                    listOf(palette.nightTop, palette.nightMid, palette.nightBottom),
```
(`LumaColors` is still used for `PopSunny` on the Undo text — keep that import.)

`feature/gallery/…/set/ItemPage.kt`: add `import com.luma.core.designsystem.LocalLumaPalette`; make `val palette = LocalLumaPalette.current` the first line of `ItemPage`'s body; replace

```kotlin
                .shadow(24.dp, CardShape, spotColor = LumaColors.PopMagenta.copy(alpha = 0.5f))
```
with

```kotlin
                .shadow(16.dp, CardShape, spotColor = palette.accent.copy(alpha = 0.18f))
```
and in the failed-state Retry pill replace `.background(LumaColors.PopMagenta, LumaShapes.Pill)` with `.background(LocalLumaPalette.current.accent, LumaShapes.Pill)`. Remove the `LumaColors` import from `ItemPage.kt` if nothing else uses it.

- [ ] **Step 6: Build, install, look**

Run: `.\gradlew.bat assembleDebug installDebug --console=plain`. On the device open a photo set: the background is a dark desaturated indigo (no strong violet glow), the card shadow is subtle. `adb logcat -d -s AndroidRuntime:E` is empty.

- [ ] **Step 7: Commit**

```powershell
git add core/designsystem feature/gallery
git commit -m "feat(designsystem): LumaPalette tokens and a calmer set screen" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 4: Album home, read-only album page, and removal of the official-album code

**Files:**
- Create: `feature/gallery/…/home/AlbumCard.kt`, `feature/gallery/…/album/AlbumViewModel.kt`, `feature/gallery/…/album/AlbumScreen.kt`
- Rewrite: `feature/gallery/…/GalleryViewModel.kt`, `feature/gallery/…/GalleryScreen.kt`
- Modify: `feature/gallery/…/home/PhotoSetCard.kt`, `core/ui/…/AlbumText.kt`, `app/…/LumaNavHost.kt`, strings in `core/ui` and `feature/gallery`, `core/designsystem/…/Color.kt`
- Delete: `feature/gallery/…/home/AlbumRow.kt`, `feature/gallery/…/home/SetActionsSheet.kt`, `core/model/…/album/Album.kt`, `core/model/…/album/OfficialAlbumKey.kt`, `core/database/…/mapper/AlbumMapper.kt`; remove the old `Album*` and `Long?`-based APIs from the DAOs/repositories

**Interfaces:**
- Consumes: Task 2 (`AlbumRef`, `AlbumSummary`, `AlbumRepository.observeSummaries/create/rename/delete`, `PhotoSetRepository.observeSummaries(ref)`), Task 3 (`LocalLumaPalette`).
- Produces:
  - `GalleryScreen(graph: LumaGraph, onBack: () -> Unit, onOpenAlbum: (AlbumRef) -> Unit)`
  - `AlbumScreen(graph: LumaGraph, ref: AlbumRef, onBack: () -> Unit, onOpenSet: (Long) -> Unit)` (Task 5 replaces this file and `AlbumViewModel.kt` with the multi-select versions)
  - `@Composable fun AlbumSummary.localizedName(): String` in `com.luma.core.ui`
  - `PhotoSetCard(...)` unchanged signature (Task 5 adds selection parameters)
  - nav route `album/{ref}` (`ref` = `AlbumRef.routeArg()`)

- [ ] **Step 1: Strings**

`core/ui/src/main/res/values/strings.xml`: delete `album_new`, `album_stickers`, `album_grids`, `album_loops`, `album_toon`, `album_anime`, `album_y2k`, `album_cyber`, `album_film`, `album_pixel`; keep `album_all`; add

```xml
    <string name="album_recent">Recent</string>
```
`core/ui/src/main/res/values-zh/strings.xml`: delete the same keys; add

```xml
    <string name="album_recent">最近</string>
```
`feature/gallery/src/main/res/values/strings.xml`: delete `set_add_to_album`, `set_new_album`, `set_remove_from_album`, `set_delete`, `set_delete_title`, `set_delete_body`, `set_added_to_album` (only the deleted `SetActionsSheet` used them — grep to confirm), add

```xml
    <string name="album_card_new">New album</string>
    <string name="album_empty_user">Move photos here from All</string>
```
`feature/gallery/src/main/res/values-zh/strings.xml`: same deletions, add

```xml
    <string name="album_card_new">新建相册</string>
    <string name="album_empty_user">从“全部”里把照片迁移到这里</string>
```

- [ ] **Step 2: Album names in `core:ui`**

Replace the whole of `core/ui/…/AlbumText.kt` with (keep the existing `cameraSticker` body as it is):

```kotlin
package com.luma.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.Sticker
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.camera.BuiltInCameraKey

/** "All" and "Recent" are localized here; user albums show their own name. */
@Composable
fun AlbumSummary.localizedName(): String = when (ref) {
    AlbumRef.All -> stringResource(R.string.album_all)
    AlbumRef.Recent -> stringResource(R.string.album_recent)
    is AlbumRef.User -> name.orEmpty()
}

/** Small badge showing which camera made an item; null for the native camera / unknown. */
fun cameraSticker(cameraKey: String?): Sticker? = when (cameraKey) {
    BuiltInCameraKey.CUTOUT -> Sticker.AlbumStickers
    BuiltInCameraKey.NINE_GRID -> Sticker.AlbumGrids
    BuiltInCameraKey.GIF -> Sticker.AlbumLoops
    else -> null
}
```

- [ ] **Step 3: Album card**

`feature/gallery/…/home/AlbumCard.kt`:

```kotlin
package com.luma.feature.gallery.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.media.MediaAsset
import com.luma.core.ui.localizedName
import com.luma.feature.gallery.R
import java.io.File

private val TileShape = RoundedCornerShape(16.dp)
private val Step = 10.dp
private val TileHeight = 128.dp

/** One album as a pile of up to three covers leaning toward the top-right, with its name and set count below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCard(
    summary: AlbumSummary,
    resolve: (String) -> File,
    swayPhase: Int,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = LocalLumaPalette.current
    val sway by rememberInfiniteTransition(label = "albumSway").animateFloat(
        -0.6f, 0.6f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(swayPhase % 4 * 600)),
        label = "albumSwayAngle",
    )
    // An empty album (or one whose sets have no cover yet) shows a single placeholder tile.
    val covers: List<MediaAsset?> = summary.covers.ifEmpty { listOf(null) }
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(TileHeight + Step * 2).graphicsLayer { rotationZ = sway }) {
            val tileWidth = maxWidth - Step * 2
            covers.indices.reversed().forEach { depth ->
                val asset = covers[depth]
                Box(
                    Modifier
                        .offset(x = Step * depth, y = Step * (2 - depth))
                        .size(tileWidth, TileHeight)
                        .shadow(5.dp, TileShape, spotColor = palette.spot)
                        .clip(TileShape)
                        .background(palette.card)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(13.dp)),
                ) {
                    if (asset != null) {
                        LocalMedia(resolve(asset.thumbnailPath ?: asset.storagePath), Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize().background(palette.background), contentAlignment = Alignment.Center) {
                            StickerImage(Sticker.AlbumAll, Modifier.size(56.dp).graphicsLayer { alpha = 0.55f })
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                summary.localizedName(),
                style = LumaType.Button,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${summary.count}", style = LumaType.Tiny, color = palette.mute)
        }
    }
}

/** Last grid cell: create a new album. */
@Composable
internal fun NewAlbumCard(onClick: () -> Unit) {
    val palette = LocalLumaPalette.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(TileHeight + Step * 2), contentAlignment = Alignment.Center) {
            StickerImage(Sticker.AlbumNew, Modifier.size(88.dp))
        }
        Text(stringResource(R.string.album_card_new), style = LumaType.Button, color = palette.mute, modifier = Modifier.padding(top = 4.dp))
    }
}
```

- [ ] **Step 4: Home view model and screen**

`feature/gallery/…/GalleryViewModel.kt` (whole file):

```kotlin
package com.luma.feature.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val graph: LumaGraph) : ViewModel() {
    /** All, Recent, then user albums; null until the first load so the screen does not flash an empty state. */
    val albums: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun import(uri: Uri, onResult: (LumaResult<*>) -> Unit) {
        viewModelScope.launch { onResult(graph.media.importFromPicker(uri)) }
    }

    fun createAlbum(name: String, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.create(name)) }
    }

    fun renameAlbum(id: Long, name: String, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    fun deleteAlbum(id: Long, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(graph) as T
    }
}
```

`feature/gallery/…/GalleryScreen.kt` (whole file):

```kotlin
package com.luma.feature.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.home.AlbumCard
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.NewAlbumCard
import com.luma.core.ui.R as UiR

private sealed interface AlbumNameRequest {
    data object Create : AlbumNameRequest
    data class Rename(val id: Long, val name: String) : AlbumNameRequest
}

/** Album-first gallery: All, Recent and the user's albums as stacked cards. Tap an album to open it. */
@Composable
fun GalleryScreen(graph: LumaGraph, onBack: () -> Unit, onOpenAlbum: (AlbumRef) -> Unit) {
    val vm: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val albums by vm.albums.collectAsState()
    var nameRequest by remember { mutableStateOf<AlbumNameRequest?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.import(uri) { r ->
                toast.show(
                    when (r) {
                        is LumaResult.Ok -> ctx.getString(R.string.gallery_import_done)
                        is LumaResult.Err -> ctx.getString(R.string.gallery_import_failed, r.error.localizedText(ctx))
                    },
                )
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(palette.background).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.backgroundTint, Color.Transparent),
                    center = Offset(size.width * 0.3f, 0f),
                    radius = size.width * 0.9f,
                ),
            )
        },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = palette.card, tint = palette.ink)
                    Text(
                        stringResource(R.string.gallery_title),
                        style = TextStyle(color = palette.ink, fontSize = 28.sp, fontWeight = FontWeight.Black),
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    LumaIconButton(
                        LumaIcon.Add, stringResource(R.string.gallery_import),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        background = palette.card, tint = palette.ink,
                    )
                }
            }
            itemsIndexed(albums.orEmpty(), key = { _, a -> a.ref.routeArg() }) { i, a ->
                val user = a.ref as? AlbumRef.User
                AlbumCard(
                    summary = a,
                    resolve = graph.store::resolve,
                    swayPhase = i,
                    onClick = { onOpenAlbum(a.ref) },
                    onLongClick = user?.let { u -> { nameRequest = AlbumNameRequest.Rename(u.id, a.name.orEmpty()) } },
                )
            }
            item(key = "new") { NewAlbumCard { nameRequest = AlbumNameRequest.Create } }
        }
    }

    when (val req = nameRequest) {
        AlbumNameRequest.Create -> AlbumNameDialog(
            title = stringResource(R.string.album_create_title),
            initial = "",
            onConfirm = { name ->
                vm.createAlbum(name) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { nameRequest = null },
        )
        is AlbumNameRequest.Rename -> AlbumNameDialog(
            title = stringResource(R.string.album_rename_title),
            initial = req.name,
            onConfirm = { name ->
                vm.renameAlbum(req.id, name) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { nameRequest = null },
            onDelete = {
                vm.deleteAlbum(req.id) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
        )
        null -> Unit
    }
}
```

- [ ] **Step 5: Album page (read-only version)**

`feature/gallery/…/album/AlbumViewModel.kt`:

```kotlin
package com.luma.feature.gallery.album

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlbumViewModel(private val graph: LumaGraph, val ref: AlbumRef) : ViewModel() {
    /** Null until the first load. */
    val sets: StateFlow<List<PhotoSetSummary>?> =
        graph.photoSets.observeSummaries(ref).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val summaries: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val album: StateFlow<AlbumSummary?> =
        summaries.map { list -> list?.firstOrNull { it.ref == ref } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** True once the user album being viewed no longer exists. */
    val albumGone: StateFlow<Boolean> =
        summaries.map { list -> ref is AlbumRef.User && list != null && list.none { it.ref == ref } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun renameAlbum(name: String, onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    /** [onResult] runs after the delete finished, so the screen closes only once the album is really gone. */
    fun deleteAlbum(onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    class Factory(private val graph: LumaGraph, private val ref: AlbumRef) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AlbumViewModel(graph, ref) as T
    }
}
```

`feature/gallery/…/album/AlbumScreen.kt`:

```kotlin
package com.luma.feature.gallery.album

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.PhotoSetCard
import com.luma.core.ui.R as UiR

/** The photo sets of one album (or All / Recent) as stacked cards. */
@Composable
fun AlbumScreen(graph: LumaGraph, ref: AlbumRef, onBack: () -> Unit, onOpenSet: (Long) -> Unit) {
    val vm: AlbumViewModel = viewModel(key = "album-${ref.routeArg()}", factory = AlbumViewModel.Factory(graph, ref))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val sets by vm.sets.collectAsState()
    val cameras by vm.cameras.collectAsState()
    val album by vm.album.collectAsState()
    val albumGone by vm.albumGone.collectAsState()
    var showRename by remember { mutableStateOf(false) }

    // Leave once, whether the album vanished or the user deleted it from the dialog.
    var closed by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closed) {
            closed = true
            onBack()
        }
    }
    LaunchedEffect(albumGone) { if (albumGone) close() }

    val title = album?.localizedName().orEmpty()
    val list = sets

    Box(
        Modifier.fillMaxSize().background(palette.background).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.backgroundTint, Color.Transparent),
                    center = Offset(size.width * 0.3f, 0f),
                    radius = size.width * 0.9f,
                ),
            )
        },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), close, background = palette.card, tint = palette.ink)
                    Text(
                        title,
                        style = TextStyle(color = palette.ink, fontSize = 24.sp, fontWeight = FontWeight.Black),
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    if (ref is AlbumRef.User) {
                        LumaIconButton(LumaIcon.More, stringResource(R.string.album_rename_title), { showRename = true }, background = palette.card, tint = palette.ink)
                    }
                }
            }
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        StickerImage(Sticker.BadgeNew, Modifier.size(120.dp))
                        Text(
                            stringResource(if (ref is AlbumRef.User) R.string.album_empty_user else R.string.gallery_empty),
                            style = LumaType.Body,
                            color = palette.mute,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
            if (list != null) {
                itemsIndexed(list, key = { _, s -> s.set.id }) { i, s ->
                    PhotoSetCard(
                        summary = s,
                        cameras = cameras,
                        resolve = graph.store::resolve,
                        swayPhase = i,
                        onClick = { onOpenSet(s.set.id) },
                        onLongClick = {},
                    )
                }
            }
        }
    }

    if (showRename) {
        AlbumNameDialog(
            title = stringResource(R.string.album_rename_title),
            initial = title,
            onConfirm = { name ->
                vm.renameAlbum(name) { r ->
                    when (r) {
                        is LumaResult.Ok -> showRename = false
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { showRename = false },
            onDelete = {
                vm.deleteAlbum { r ->
                    when (r) {
                        is LumaResult.Ok -> {
                            showRename = false
                            close()
                        }
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
        )
    }
}
```

- [ ] **Step 6: Calm the set card**

`feature/gallery/…/home/PhotoSetCard.kt`: add `import com.luma.core.designsystem.LocalLumaPalette`, make `val palette = LocalLumaPalette.current` the first line of the `PhotoSetCard` body, and make these exact replacements:

- `.shadow(8.dp, TileShape, spotColor = LumaColors.PopViolet.copy(alpha = 0.3f))` → `.shadow(6.dp, TileShape, spotColor = palette.spot)`
- `.background(Color.White)` (the tile background, first occurrence inside the tile `Box`) → `.background(palette.card)`
- `Box(Modifier.fillMaxSize().background(LumaColors.GalleryPaper))` → `Box(Modifier.fillMaxSize().background(palette.background))`
- `.background(Brush.horizontalGradient(listOf(LumaColors.PopMagenta, LumaColors.PopOrange)), LumaShapes.Pill)` → `.background(palette.accent, LumaShapes.Pill)`
- `color = Color(0xFF7A6CA6),` → `color = palette.mute,`

Remove imports that became unused (`LumaColors`, `Brush`, maybe `Color`).

- [ ] **Step 7: Navigation**

`app/…/LumaNavHost.kt`: add imports `com.luma.core.model.album.AlbumRef` and `com.luma.feature.gallery.album.AlbumScreen` (add `implementation(project(":core:model"))` to `app/build.gradle.kts` if the import does not resolve); extend `Routes`:

```kotlin
    const val ALBUM = "album/{ref}"

    fun album(ref: AlbumRef) = "album/${ref.routeArg()}"
```
and replace the gallery destination with:

```kotlin
        composable(Routes.GALLERY) {
            GalleryScreen(graph = app, onBack = { nav.popBackStack() }, onOpenAlbum = { nav.navigate(Routes.album(it)) })
        }
        composable(Routes.ALBUM, arguments = listOf(navArgument("ref") { type = NavType.StringType })) { entry ->
            AlbumScreen(
                graph = app,
                ref = AlbumRef.parse(entry.arguments?.getString("ref")),
                onBack = { nav.popBackStack() },
                onOpenSet = { nav.navigate(Routes.set(it)) },
            )
        }
```

- [ ] **Step 8: Remove what the new UI replaced**

```powershell
git rm -q feature/gallery/src/main/kotlin/com/luma/feature/gallery/home/AlbumRow.kt feature/gallery/src/main/kotlin/com/luma/feature/gallery/home/SetActionsSheet.kt core/model/src/main/kotlin/com/luma/core/model/album/Album.kt core/model/src/main/kotlin/com/luma/core/model/album/OfficialAlbumKey.kt core/database/src/main/kotlin/com/luma/core/database/mapper/AlbumMapper.kt
```
Then delete (and drop their now-unused imports):
- `AlbumDao`: `observeAlbums`, `addSet`, `removeSet`.
- `AlbumRepository`: `observeAlbums`, `addSet`, `removeSet`.
- `PhotoSetDao`: the `observeSummaries(albumId: Long?)` overload (the `AlbumRef` one stays; if you left the `split(", ")` alias inline there, it goes with it).
- `PhotoSetRepository`: `observeSummaries(albumId: Long?)`.
- `core/designsystem/…/Color.kt`: `GalleryPaper`, `NightTop`, `NightMid`, `NightBottom` (after `grep -rn "GalleryPaper\|NightTop\|NightMid\|NightBottom" --include=*.kt .` shows only `LumaPalette.kt`'s own property names).

Keep the `Sticker` enum entries and drawables for the unused style albums (Toon, Anime, Y2k, Cyber, Film, Pixel); they are reserved for the upcoming style cameras.

- [ ] **Step 9: Build, install, check on the device**

Run: `.\gradlew.bat :core:model:test assembleDebug installDebug --console=plain` → `BUILD SUCCESSFUL`.
On the device (open the gallery from the camera page; `adb logcat -c` first; screenshots via `adb shell screencap -p /sdcard/x.png`, `adb pull`, shrink with System.Drawing to integer sizes):
1. The gallery shows the title, **All**, **Recent** cards (three stacked covers leaning top-right) and a "New album" card; no rainbow glow, background is a calm paper tone.
2. Tap **All** → the photo-set cards; tap a card → the set page (still opens); back twice returns to the gallery.
3. "New album" → type `Trip` → the card appears after Recent; tap it → empty state "Move photos here from All"; the ⋯ button opens the rename dialog; rename to `Trips`; delete → the page closes once and the card is gone.
4. `adb logcat -d -s AndroidRuntime:E` is empty.

- [ ] **Step 10: Commit**

```powershell
git add -A
git commit -m "feat(gallery): album-first home and album page" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 5: Multi-select — move, share, delete

**Files:**
- Rewrite: `feature/gallery/…/album/AlbumViewModel.kt`, `feature/gallery/…/album/AlbumScreen.kt` (these supersede the Task 4 versions)
- Create: `feature/gallery/…/album/MoveSheet.kt`, `feature/gallery/…/album/DeleteSetsDialog.kt`
- Modify: `feature/gallery/…/home/PhotoSetCard.kt`, strings in `feature/gallery`

**Interfaces:**
- Consumes: Task 2 (`AlbumRepository.moveSets/create`, `PhotoSetRepository.deleteSets/coversForShare`, `PhotoSetSummary.albumId`, `WorkRepository.shareIntent`), Task 4 (`AlbumNameDialog`, `AlbumSummary.localizedName`, `PhotoSetCard`).
- Produces: `PhotoSetCard(…, onLongClick: () -> Unit, selecting: Boolean = false, selected: Boolean = false)`; `AlbumViewModel` gains `selecting`, `selectedIds`, `userAlbums`, `startSelecting/toggle/selectAll/clearSelection/moveTo/moveToNew/deleteSelected/share`.

- [ ] **Step 1: Strings**

`feature/gallery/src/main/res/values/strings.xml` — add:

```xml
    <string name="album_selected_count">%1$d selected</string>
    <string name="album_select_all">Select all</string>
    <string name="album_action_move">Move</string>
    <string name="album_action_share">Share</string>
    <string name="album_action_delete">Delete</string>
    <string name="album_move_title">Move to</string>
    <string name="album_move_new">＋ New album…</string>
    <string name="album_move_out">Remove from album</string>
    <string name="album_moved">Moved</string>
    <string name="album_share_empty">Nothing to share yet</string>
    <string name="sets_delete_body">The originals and everything made from them will be gone.</string>
    <string name="sets_deleted_partial">%1$d couldn\'t be deleted</string>
    <plurals name="sets_delete_title">
        <item quantity="one">Delete this set?</item>
        <item quantity="other">Delete %1$d sets?</item>
    </plurals>
```
`feature/gallery/src/main/res/values-zh/strings.xml` — add:

```xml
    <string name="album_selected_count">已选 %1$d</string>
    <string name="album_select_all">全选</string>
    <string name="album_action_move">迁移</string>
    <string name="album_action_share">分享</string>
    <string name="album_action_delete">删除</string>
    <string name="album_move_title">迁移到</string>
    <string name="album_move_new">＋ 新建相册…</string>
    <string name="album_move_out">移出相册</string>
    <string name="album_moved">已迁移</string>
    <string name="album_share_empty">暂时没有可分享的内容</string>
    <string name="sets_delete_body">原图和由它生成的所有照片都会被删除。</string>
    <string name="sets_deleted_partial">有 %1$d 组删除失败</string>
    <plurals name="sets_delete_title">
        <item quantity="other">删除选中的 %1$d 组？</item>
    </plurals>
```

- [ ] **Step 2: Selection overlay on the card**

`feature/gallery/…/home/PhotoSetCard.kt`: add imports `androidx.compose.foundation.shape.CircleShape`, `com.luma.core.designsystem.LumaIcon`, `com.luma.core.designsystem.LumaIconGlyph`. Extend the signature:

```kotlin
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
) {
```
Replace `.graphicsLayer { rotationZ = sway }` with

```kotlin
            .graphicsLayer {
                rotationZ = if (selecting) 0f else sway
                alpha = if (selecting && !selected) 0.7f else 1f
            }
```
and add this block as the last child of the `BoxWithConstraints` (after the time-ago `Text`):

```kotlin
        if (selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(26.dp)
                    .background(if (selected) palette.accent else palette.card.copy(alpha = 0.85f), CircleShape)
                    .border(2.dp, if (selected) palette.card else palette.mute, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) LumaIconGlyph(LumaIcon.Check, Color.White, size = 16.dp)
            }
        }
```

- [ ] **Step 3: View model (whole file)**

`feature/gallery/…/album/AlbumViewModel.kt`:

```kotlin
package com.luma.feature.gallery.album

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AlbumViewModel(private val graph: LumaGraph, val ref: AlbumRef) : ViewModel() {
    /** Null until the first load. */
    val sets: StateFlow<List<PhotoSetSummary>?> =
        graph.photoSets.observeSummaries(ref).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val summaries: StateFlow<List<AlbumSummary>?> =
        graph.albums.observeSummaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val album: StateFlow<AlbumSummary?> =
        summaries.map { list -> list?.firstOrNull { it.ref == ref } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** True once the user album being viewed no longer exists. */
    val albumGone: StateFlow<Boolean> =
        summaries.map { list -> ref is AlbumRef.User && list != null && list.none { it.ref == ref } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** User albums, for the move sheet. */
    val userAlbums: StateFlow<List<AlbumSummary>> =
        summaries.map { list -> list.orEmpty().filter { it.ref is AlbumRef.User } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selecting = MutableStateFlow(false)
    val selecting: StateFlow<Boolean> = _selecting.asStateFlow()
    private val picked = MutableStateFlow<Set<Long>>(emptySet())

    /** Picked sets that are still in this album (a set moved away by another action drops out). */
    val selectedIds: StateFlow<Set<Long>> =
        combine(sets, picked) { list, p -> p intersect list.orEmpty().map { it.set.id }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun startSelecting(id: Long) {
        _selecting.value = true
        picked.value = setOf(id)
    }

    fun toggle(id: Long) = picked.update { if (id in it) it - id else it + id }

    fun selectAll() {
        picked.value = sets.value.orEmpty().map { it.set.id }.toSet()
    }

    fun clearSelection() {
        _selecting.value = false
        picked.value = emptySet()
    }

    /** Files the selection into [albumId]; null takes it out of its album. */
    fun moveTo(albumId: Long?, onResult: (LumaResult<Unit>) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val r = graph.albums.moveSets(ids, albumId)
            if (r is LumaResult.Ok) clearSelection()
            onResult(r)
        }
    }

    /** Creates an album called [name] and files the selection into it. */
    fun moveToNew(name: String, onResult: (LumaResult<Unit>) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            when (val created = graph.albums.create(name)) {
                is LumaResult.Err -> onResult(created)
                is LumaResult.Ok -> {
                    val r = graph.albums.moveSets(ids, created.value)
                    if (r is LumaResult.Ok) clearSelection()
                    onResult(r)
                }
            }
        }
    }

    /** Deletes the selected sets; [onResult] gets how many could not be deleted. */
    fun deleteSelected(onResult: (failed: Int) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val failed = graph.photoSets.deleteSets(ids)
            clearSelection()
            onResult(failed)
        }
    }

    /** One image per selected set; null when none of them has anything to share. */
    fun share(onResult: (Intent?) -> Unit) {
        val ids = selectedIds.value
        viewModelScope.launch {
            val assets = graph.photoSets.coversForShare(ids)
            onResult(if (assets.isEmpty()) null else graph.works.shareIntent(assets))
        }
    }

    fun renameAlbum(name: String, onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    /** [onResult] runs after the delete finished, so the screen closes only once the album is really gone. */
    fun deleteAlbum(onResult: (LumaResult<Unit>) -> Unit) {
        val id = (ref as? AlbumRef.User)?.id ?: return
        viewModelScope.launch { onResult(graph.albums.delete(id)) }
    }

    class Factory(private val graph: LumaGraph, private val ref: AlbumRef) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AlbumViewModel(graph, ref) as T
    }
}
```

- [ ] **Step 4: Move sheet and delete dialog**

`feature/gallery/…/album/MoveSheet.kt`:

```kotlin
package com.luma.feature.gallery.album

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LumaType
import com.luma.core.model.album.AlbumRef
import com.luma.core.model.album.AlbumSummary
import com.luma.core.ui.localizedName
import com.luma.feature.gallery.R

/** Where to move the selected sets: out of their album, into an existing user album, or into a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveSheet(
    albums: List<AlbumSummary>,
    currentAlbumId: Long?,
    canRemove: Boolean,
    onMoveTo: (Long) -> Unit,
    onRemove: () -> Unit,
    onNewAlbum: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalLumaPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.card) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.album_move_title),
                style = LumaType.Section,
                color = palette.ink,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (canRemove) SheetRow(stringResource(R.string.album_move_out), palette.ink, true, onRemove)
            albums.forEach { a ->
                val id = (a.ref as? AlbumRef.User)?.id ?: return@forEach
                val here = id == currentAlbumId
                SheetRow(a.localizedName(), if (here) palette.mute else palette.ink, !here) { onMoveTo(id) }
            }
            SheetRow(stringResource(R.string.album_move_new), palette.accent, true, onNewAlbum)
        }
    }
}

@Composable
private fun SheetRow(label: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = LumaType.Button,
        color = color,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
    )
}
```

`feature/gallery/…/album/DeleteSetsDialog.kt`:

```kotlin
package com.luma.feature.gallery.album

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.LumaColors
import com.luma.feature.gallery.R
import com.luma.core.ui.R as UiR

@Composable
internal fun ConfirmDeleteSetsDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val resources = LocalContext.current.resources
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(resources.getQuantityString(R.plurals.sets_delete_title, count, count)) },
        text = { Text(stringResource(R.string.sets_delete_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(UiR.string.action_delete), color = LumaColors.ErrorCoral) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) } },
    )
}
```

- [ ] **Step 5: Album screen with selection (whole file)**

`feature/gallery/…/album/AlbumScreen.kt`:

```kotlin
package com.luma.feature.gallery.album

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaPalette
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.AlbumRef
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.PhotoSetCard
import com.luma.core.ui.R as UiR

/** The photo sets of one album (or All / Recent). Long-press a card to select; then move, share or delete. */
@Composable
fun AlbumScreen(graph: LumaGraph, ref: AlbumRef, onBack: () -> Unit, onOpenSet: (Long) -> Unit) {
    val vm: AlbumViewModel = viewModel(key = "album-${ref.routeArg()}", factory = AlbumViewModel.Factory(graph, ref))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val palette = LocalLumaPalette.current
    val sets by vm.sets.collectAsState()
    val cameras by vm.cameras.collectAsState()
    val album by vm.album.collectAsState()
    val albumGone by vm.albumGone.collectAsState()
    val userAlbums by vm.userAlbums.collectAsState()
    val selecting by vm.selecting.collectAsState()
    val selected by vm.selectedIds.collectAsState()
    var showRename by remember { mutableStateOf(false) }
    var showMove by remember { mutableStateOf(false) }
    var showNewAlbum by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Leave once, whether the album vanished or the user deleted it from the dialog.
    var closed by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closed) {
            closed = true
            onBack()
        }
    }
    LaunchedEffect(albumGone) { if (albumGone) close() }
    BackHandler(enabled = selecting) { vm.clearSelection() }

    val title = album?.localizedName().orEmpty()
    val list = sets
    val anyFiled = list.orEmpty().any { it.set.id in selected && it.albumId != null }
    val onMoved: (LumaResult<Unit>) -> Unit = { r ->
        toast.show(
            when (r) {
                is LumaResult.Ok -> ctx.getString(R.string.album_moved)
                is LumaResult.Err -> r.error.localizedText(ctx)
            },
        )
    }

    Box(
        Modifier.fillMaxSize().background(palette.background).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(palette.backgroundTint, Color.Transparent),
                    center = Offset(size.width * 0.3f, 0f),
                    radius = size.width * 0.9f,
                ),
            )
        },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (selecting) 104.dp else 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_close), vm::clearSelection, background = palette.card, tint = palette.ink)
                        Text(
                            stringResource(R.string.album_selected_count, selected.size),
                            style = TextStyle(color = palette.ink, fontSize = 20.sp, fontWeight = FontWeight.Black),
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        Text(
                            stringResource(R.string.album_select_all),
                            style = LumaType.Button,
                            color = palette.accent,
                            modifier = Modifier.clickable { vm.selectAll() }.padding(8.dp),
                        )
                    } else {
                        LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), close, background = palette.card, tint = palette.ink)
                        Text(
                            title,
                            style = TextStyle(color = palette.ink, fontSize = 24.sp, fontWeight = FontWeight.Black),
                            maxLines = 1,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        if (ref is AlbumRef.User) {
                            LumaIconButton(LumaIcon.More, stringResource(R.string.album_rename_title), { showRename = true }, background = palette.card, tint = palette.ink)
                        }
                    }
                }
            }
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        StickerImage(Sticker.BadgeNew, Modifier.size(120.dp))
                        Text(
                            stringResource(if (ref is AlbumRef.User) R.string.album_empty_user else R.string.gallery_empty),
                            style = LumaType.Body,
                            color = palette.mute,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
            if (list != null) {
                itemsIndexed(list, key = { _, s -> s.set.id }) { i, s ->
                    PhotoSetCard(
                        summary = s,
                        cameras = cameras,
                        resolve = graph.store::resolve,
                        swayPhase = i,
                        onClick = { if (selecting) vm.toggle(s.set.id) else onOpenSet(s.set.id) },
                        onLongClick = { if (selecting) vm.toggle(s.set.id) else vm.startSelecting(s.set.id) },
                        selecting = selecting,
                        selected = s.set.id in selected,
                    )
                }
            }
        }

        if (selecting) {
            val hasSelection = selected.isNotEmpty()
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .shadow(8.dp, LumaShapes.Pill, spotColor = palette.spot)
                    .background(palette.card, LumaShapes.Pill)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ActionPill(stringResource(R.string.album_action_move), palette.ink, hasSelection) { showMove = true }
                ActionPill(stringResource(R.string.album_action_share), palette.ink, hasSelection) {
                    vm.share { intent ->
                        if (intent == null) toast.show(ctx.getString(R.string.album_share_empty)) else ctx.startActivity(intent)
                    }
                }
                ActionPill(stringResource(R.string.album_action_delete), LumaColors.ErrorCoral, hasSelection) { confirmDelete = true }
            }
        }
    }

    if (showMove) {
        MoveSheet(
            albums = userAlbums,
            currentAlbumId = (ref as? AlbumRef.User)?.id,
            canRemove = anyFiled,
            onMoveTo = { id ->
                showMove = false
                vm.moveTo(id, onMoved)
            },
            onRemove = {
                showMove = false
                vm.moveTo(null, onMoved)
            },
            onNewAlbum = {
                showMove = false
                showNewAlbum = true
            },
            onDismiss = { showMove = false },
        )
    }

    if (showNewAlbum) {
        AlbumNameDialog(
            title = stringResource(R.string.album_create_title),
            initial = "",
            onConfirm = { name ->
                vm.moveToNew(name) { r ->
                    if (r is LumaResult.Ok) showNewAlbum = false
                    onMoved(r)
                }
            },
            onDismiss = { showNewAlbum = false },
        )
    }

    if (confirmDelete) {
        ConfirmDeleteSetsDialog(
            count = selected.size,
            onConfirm = {
                confirmDelete = false
                vm.deleteSelected { failed ->
                    if (failed > 0) toast.show(ctx.getString(R.string.sets_deleted_partial, failed))
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (showRename) {
        AlbumNameDialog(
            title = stringResource(R.string.album_rename_title),
            initial = title,
            onConfirm = { name ->
                vm.renameAlbum(name) { r ->
                    when (r) {
                        is LumaResult.Ok -> showRename = false
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { showRename = false },
            onDelete = {
                vm.deleteAlbum { r ->
                    when (r) {
                        is LumaResult.Ok -> {
                            showRename = false
                            close()
                        }
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
        )
    }
}

@Composable
private fun ActionPill(label: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = LumaType.Button,
        color = color,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
```

- [ ] **Step 6: Build and check on the device**

Run: `.\gradlew.bat assembleDebug installDebug --console=plain` → `BUILD SUCCESSFUL`.
On the device (`adb logcat -c` first):
1. Open **All**, long-press a card → selection mode: check circles on every card, the title becomes "N selected", a bottom bar shows Move / Share / Delete; back exits selection before leaving the page. Tap two more cards → count 3; **Select all** → every card checked; with nothing selected the bar buttons are dimmed and inert.
2. **Move** → sheet lists your albums, "＋ New album…" → name `Trip` → toast "Moved"; open the `Trip` card: the sets are there and are gone from no other view except they now show only once (All still lists them). In `Trip`, select one → Move → "Remove from album" is offered and works; in **All**, selecting only unfiled sets does not show "Remove from album".
3. Move a set from `Trip` to another album (current album row is dimmed and not clickable); the moved set leaves `Trip` while it is open and the page does not crash (even if it was the last one: empty state stays, page stays open).
4. **Share** with 2–3 sets → the system chooser with several images; a selection made only of a set whose work failed (no cover) → "Nothing to share yet", no chooser.
5. **Delete** → confirm "Delete 2 sets?" → they disappear from All and Recent; the home card counts update.
6. Delete the album you are viewing from the ⋯ dialog → the page closes once and returns to the gallery.
7. Switch the app language (⋯ on the camera page → language) and repeat the first screen: all texts are localized. `adb logcat -d -s AndroidRuntime:E` is empty.

- [ ] **Step 7: Commit**

```powershell
git add -A
git commit -m "feat(gallery): multi-select move, share and delete in albums" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 6: Docs and full verification

**Files:**
- Modify: `README.md`, `docs/develop/plan/android-implementation-guide.md`

- [ ] **Step 1: Docs**

- `README.md`: in the features list, replace the “照片集合图库” bullet with: `- **相册优先的图库**：先看到“全部 / 最近 / 自建相册”，点进相册后以叠放卡片浏览照片集，可多选迁移、分享、删除；点开照片集左右滑动，用相机轮盘再创作，上滑删除可撤销；拍完照片以“神灯”动画收入图库。` In the module tree change the `gallery/` comment to `# 图库：相册首页、相册页多选、照片集合详情与再创作`.
- `docs/develop/plan/android-implementation-guide.md`: in the module tree make the same `gallery/` comment change; in §3 add `album/{ref}` (`ref` = `all` / `recent` / album id) to the route list between `gallery` and `set/{id}`; where §1 or Phase 5 describes the gallery home as a list of stacked photo-set cards, say that the home shows albums (All, Recent, user albums) and each album page shows the stacked photo-set cards; mention that official style albums were removed in schema v4.

- [ ] **Step 2: Full verification**

Run: `python docs/database/verify_migrations.py` → `OK: schema v4 and migrations agree`
Run: `.\gradlew.bat :core:model:test :core:common:test :core:image:testDebugUnitTest :core:designsystem:testDebugUnitTest :core:sensor:testDebugUnitTest assembleDebug installDebug --console=plain` → `BUILD SUCCESSFUL`, all tests pass.
On the device, which still holds a v3 database: the app opens (migration ran). Pull the database to confirm the upgrade (`adb exec-out run-as com.luma.app cat databases/luma.db > …` and the `-wal` file next to it, written with `cmd /c`, then query with Python's `sqlite3`): `PRAGMA user_version` = 4, `SELECT count(*) FROM album WHERE album_origin = 0` = 0, `PRAGMA index_list(album_photo_set)` lists `idx_album_photo_set_one` as unique, `camera_profile` has no `style_key`. Then run the Task 4 and Task 5 device checklists once more end-to-end in English and in Chinese. `adb logcat -d -s AndroidRuntime:E` is empty.

- [ ] **Step 3: Commit**

```powershell
git add README.md docs
git commit -m "docs: album-first gallery" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

