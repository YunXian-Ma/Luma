# Gallery Photo Sets Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rebuild the gallery around photo sets that start from an original, with official/user albums, in-set re-creation through the camera dial, a genie capture animation and the sticker visual style.

**Architecture:** Schema v3 adds `photo_set`, `album`, `album_photo_set` and set columns; DAOs keep set bookkeeping (cover, activity time, official album membership) inside the same write transaction as the work change. Pure domain rules (item order, primary asset, re-create eligibility, time buckets, square crop, genie mesh) live in plain Kotlin with JVM unit tests. The camera dial moves to `core:ui` so the camera page and the set page share it.

**Tech Stack:** Kotlin 2.4.10, Jetpack Compose (foundation pager, material3), AndroidX SQLite bundled (STRICT), WorkManager, CameraX 1.7, Coil 3.6.3 (gif + video decoders), ML Kit selfie segmentation, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-28-gallery-photo-sets-design.md`

## Global Constraints

- SQLite 3.37+ `STRICT` tables, UTC epoch-millisecond timestamps, no SQL `FOREIGN KEY`; editing `docs/database/schema.sql` requires bumping `PRAGMA user_version` and adding the matching step + `CURRENT_VERSION` in `core/database/.../migration/Migrations.kt`.
- New schema version: `PRAGMA user_version = 3`.
- Module rules: `:feature:*` depend only on `:core:*`/`:service:*`, never on each other; `:core:*` never depends on `:feature:*`/`:service:*`; navigation lives in `:app`.
- One model/DAO/repository per file, grouped by domain subpackage; no aggregate files.
- i18n: no user-facing literals in Kotlin; English in `res/values/strings.xml`, Chinese in `res/values-zh/strings.xml`; core layers throw `LumaException(LumaError.X)`.
- Non-destructive: originals are only removed when the user deletes them explicitly.
- Official album keys: `stickers`, `grids`, `loops`, `toon`, `anime`, `y2k`, `cyber`, `film`, `pixel`; camera `style_key`: cutout→`stickers`, nine-grid→`grids`, gif→`loops`.
- Undo window for in-set delete: 5 seconds. Genie duration: 620 ms, then icon bounce to 1.22×.
- Album names: 1–18 characters after trim.
- Commit messages use Conventional Commits with the trailer `Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>`.

## Review Focus

- Deleting the last remaining item of a set: the set disappears from the home grid and the set screen closes instead of showing an empty pager.
- Re-creating from an item whose source file is missing or undecodable (e.g. a video original, a deleted input): the new item ends in the failed state with a localized reason and Retry, never a crash.
- Leaving the set screen (or the process dying) inside the 5-second undo window: leaving commits the delete; process death leaves the item intact.
- Migrating a v2 database whose work references an input asset that no longer exists: the work still lands in a set of its own and nothing is dropped.
- Two captures in quick succession while a genie animation is running: the second animation replaces the first, no crash, badge reflects the latest state.

---

## File Map

| Area | Create | Modify | Delete |
|---|---|---|---|
| Schema | `docs/database/fixtures/schema_v2.sql`, `docs/database/verify_migrations.py` | `docs/database/schema.sql`, `docs/database/database-design.md`, `core/database/.../migration/Migrations.kt` | — |
| Domain | `core/model/.../photoset/{PhotoSet,PhotoSetItem,PhotoSetSummary,PhotoSetItems,CaptureResult}.kt`, `core/model/.../album/{Album,OfficialAlbumKey}.kt`, `core/model/.../camera/RecreateRules.kt`, `core/common/.../TimeAgo.kt`, `core/image/.../SquareCrop.kt` + tests | `core/model/.../media/MediaAsset.kt`, `media/NewMediaAsset.kt`, `work/CreativeWork.kt`, `work/NewWork.kt`, `Limits.kt`, `core/image/.../BitmapLoader.kt` | `media/AssetWithWorkCount.kt` |
| Teardown | — | `settings.gradle.kts`, `app/build.gradle.kts`, `LumaNavHost.kt`, gallery files, data/dao files | `feature/reveal`, `feature/studio-*`, `OriginalDetailScreen.kt`, `AssetPickerGrid` |
| Data | `core/database/.../dao/{PhotoSetDao,AlbumDao,WorkAssets,PhotoSetSql}.kt`, `mapper/{PhotoSetMapper,AlbumMapper}.kt`, `core/data/.../repository/{PhotoSetRepository,AlbumRepository}.kt` | `CreativeWorkDao`, `MediaAssetDao`, mappers, `MediaRepository`, `WorkRepository`, `WorkProcessor`, `LumaGraph`, `LumaApplication`, `CameraViewModel`, `CameraScreen` | — |
| Design system | `core/designsystem/.../{Sticker,Badges,Checkerboard,GenieMath,GenieOverlay,LumaImageLoader}.kt`, `res/drawable-nodpi/sticker_*.webp`, test | `core/designsystem/build.gradle.kts`, `app/build.gradle.kts` | — |
| Shared UI | `core/ui/.../{AlbumText,TimeText}.kt` | `core/ui/build.gradle.kts`, strings | — |
| Camera | — | `CameraScreen.kt`, `CameraOverlays.kt`, `CameraViewModel.kt`; move `ArcCameraSelector.kt`, `CameraCover.kt` → `core/ui/.../camera/` | — |
| Gallery | `home/{AlbumRow,PhotoSetCard,SetActionsSheet,AlbumNameDialog}.kt`, `set/{PhotoSetScreen,PhotoSetViewModel,ItemPage,GridTileViewer,ShareMenu,PageDots}.kt` | `GalleryScreen.kt`, `GalleryViewModel.kt`, strings | — |

Paths below abbreviate `src/main/kotlin/com/luma/<module path>` as `…`. Full roots: `core/model/src/main/kotlin/com/luma/core/model/`, `core/database/src/main/kotlin/com/luma/core/database/`, `core/data/src/main/kotlin/com/luma/core/data/`, `core/designsystem/src/main/kotlin/com/luma/core/designsystem/`, `core/ui/src/main/kotlin/com/luma/core/ui/`, `feature/gallery/src/main/kotlin/com/luma/feature/gallery/`, `feature/camera/src/main/kotlin/com/luma/feature/camera/`.

Build/test commands (PowerShell, repo root):
- Unit tests: `.\gradlew.bat :core:model:test :core:common:test :core:image:testDebugUnitTest :core:designsystem:testDebugUnitTest --console=plain`
- App build + install: `.\gradlew.bat installDebug --console=plain`
- Migration check: `python docs/database/verify_migrations.py`

---

### Task 1: Schema v3 and migration with a repeatable verifier

**Files:**
- Create: `docs/database/fixtures/schema_v2.sql` (frozen copy of the current v2 script)
- Create: `docs/database/verify_migrations.py`
- Modify: `docs/database/schema.sql`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt`
- Modify: `docs/database/database-design.md`

**Interfaces:**
- Produces: tables `photo_set(photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at)`, `album(album_id, album_key, album_origin, name, sort_order, created_at)`, `album_photo_set(album_id, photo_set_id, added_at)`; columns `media_asset.photo_set_id`, `creative_work.photo_set_id`, `camera_profile.style_key`. Official album ids 1–9 in key order `stickers, grids, loops, toon, anime, y2k, cyber, film, pixel`. Works without a resolvable input get set id `1000000000 + creative_work_id`.

- [ ] **Step 1: Freeze the v2 script as a fixture (before editing schema.sql)**

```powershell
New-Item -ItemType Directory -Force docs\database\fixtures | Out-Null
python -c "import subprocess,io;io.open('docs/database/fixtures/schema_v2.sql','w',encoding='utf-8',newline='\n').write(subprocess.run(['git','show','HEAD:docs/database/schema.sql'],capture_output=True).stdout.decode('utf-8'))"
```

- [ ] **Step 2: Write the verifier (fails until v3 exists)**

`docs/database/verify_migrations.py`:

```python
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
  (20, 1, 2, 'outputs/cut.png', 'image/png', 1100),
  (21, 1, 2, 'outputs/t1.jpg', 'image/jpeg', 1200),
  (22, 3, 2, 'outputs/loop.gif', 'image/gif', 1300);
INSERT INTO creative_work (creative_work_id, work_kind, status, camera_profile_id, created_at) VALUES
  (1, 1, 2, 3, 1100),
  (2, 4, 2, 4, 1200),
  (3, 3, 2, NULL, 1300),
  (4, 6, 3, NULL, 1400),
  (5, 0, 2, 1, 1500);
INSERT INTO creative_work_asset (creative_work_id, media_asset_id, asset_role, position) VALUES
  (1, 10, 1, 0), (1, 20, 2, 0),
  (2, 10, 1, 0), (2, 21, 2, 0),
  (3, 20, 1, 0), (3, 22, 2, 0),
  (4, 99, 1, 0),
  (5, 11, 1, 0), (5, 11, 2, 0);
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
for work_id, set_id in [(1, 10), (2, 10), (3, 10), (5, 11)]:
    if one("SELECT photo_set_id FROM creative_work WHERE creative_work_id = ?", work_id) != set_id:
        fail(f"work {work_id} should be in set {set_id}")
if one("SELECT photo_set_id FROM creative_work WHERE creative_work_id = 4") != 1000000004:
    fail("work with a dangling input must get its own set")
if one("SELECT COUNT(*) FROM photo_set WHERE photo_set_id = 1000000004") != 1:
    fail("own set for work 4 missing")
for asset_id in (20, 21, 22):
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
```

- [ ] **Step 3: Run it and confirm it fails**

Run: `python docs/database/verify_migrations.py`
Expected: `FAIL: schema.sql must end at user_version 3`

- [ ] **Step 4: Update `docs/database/schema.sql` to v3**

In `media_asset`, change the last column line and add the set column:

```sql
  -- Last metadata update time in UTC epoch milliseconds; advanced by a trigger on update.
  updated_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Photo set this file belongs to (original or generated output).
  photo_set_id INTEGER
) STRICT;
```

After `idx_media_asset_kind_created` add:

```sql
-- Files of one photo set (cleanup and set deletion).
CREATE INDEX idx_media_asset_set
  ON media_asset (photo_set_id);
```

In `camera_profile`, insert between `updated_at` and the `CHECK`:

```sql
  -- Last profile update time in UTC epoch milliseconds; advanced by a trigger on update.
  updated_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  -- Official album key that results of this camera are filed under; NULL = none.
  style_key TEXT,
```

In `creative_work`, change the last column and add:

```sql
  -- First time the user opened the completed work; null drives the prototype's unread marker.
  viewed_at INTEGER,
  -- Photo set the work belongs to.
  photo_set_id INTEGER
) STRICT;
```

After `idx_creative_work_unseen_done` add:

```sql
-- Items of one photo set, newest first.
CREATE INDEX idx_creative_work_set_created
  ON creative_work (photo_set_id, created_at DESC, creative_work_id DESC);
```

After the `idx_creative_work_asset_media_role` index add:

```sql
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
  -- Display order within its origin.
  sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
  -- Album creation time in UTC epoch milliseconds.
  created_at INTEGER NOT NULL DEFAULT (CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)),
  CHECK (
    (album_origin = 0 AND album_key IS NOT NULL AND name IS NULL)
    OR (album_origin = 1 AND album_key IS NULL AND length(trim(name)) BETWEEN 1 AND 18)
  )
) STRICT;

-- album_photo_set: which sets are in which album.
CREATE TABLE album_photo_set (
  album_id INTEGER NOT NULL,
  photo_set_id INTEGER NOT NULL,
  -- Time the set was added, UTC epoch milliseconds.
  added_at INTEGER NOT NULL,
  PRIMARY KEY (album_id, photo_set_id)
) STRICT, WITHOUT ROWID;

-- Album memberships of one set (set deletion, long-press menu).
CREATE INDEX idx_album_photo_set_set
  ON album_photo_set (photo_set_id);
```

Replace the camera seed and version footer with:

```sql
-- Built-in profiles: native photo, portrait cutout (on-device ML), nine-grid split and GIF.
INSERT INTO camera_profile (
  camera_profile_id, profile_key, profile_origin, camera_kind, name, description,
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

- [ ] **Step 5: Add the v2 → v3 step to `Migrations.kt`**

Set `const val CURRENT_VERSION = 3L` and append to `steps` (after the `1L to listOf(...)` entry, keeping the exact closing indentation `        ),`):

```kotlin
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
            // Every camera/picker original roots its own set; the set id reuses the asset id.
            """INSERT INTO photo_set (photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at)
               SELECT media_asset_id, media_asset_id, media_asset_id, created_at, created_at
               FROM media_asset WHERE origin_kind IN (0, 1)""",
            "UPDATE media_asset SET photo_set_id = media_asset_id WHERE origin_kind IN (0, 1)",
            // Works join the set of their first input; run twice so works fed by another work's output resolve too.
            """UPDATE creative_work SET photo_set_id = (
                 SELECT m.photo_set_id FROM creative_work_asset l JOIN media_asset m ON m.media_asset_id = l.media_asset_id
                 WHERE l.creative_work_id = creative_work.creative_work_id AND l.asset_role = 1
                 ORDER BY l.position LIMIT 1)
               WHERE photo_set_id IS NULL""",
            """UPDATE media_asset SET photo_set_id = (
                 SELECT w.photo_set_id FROM creative_work_asset l JOIN creative_work w ON w.creative_work_id = l.creative_work_id
                 WHERE l.media_asset_id = media_asset.media_asset_id AND l.asset_role = 2 AND w.photo_set_id IS NOT NULL LIMIT 1)
               WHERE photo_set_id IS NULL""",
            """UPDATE creative_work SET photo_set_id = (
                 SELECT m.photo_set_id FROM creative_work_asset l JOIN media_asset m ON m.media_asset_id = l.media_asset_id
                 WHERE l.creative_work_id = creative_work.creative_work_id AND l.asset_role = 1
                 ORDER BY l.position LIMIT 1)
               WHERE photo_set_id IS NULL""",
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
```

- [ ] **Step 6: Run the verifier and the SQLite CLI check**

Run: `python docs/database/verify_migrations.py` → Expected: `OK: schema v3 and migrations agree`
Run: `D:\Android\Sdk\platform-tools\sqlite3.exe :memory: ".read docs/database/schema.sql" "PRAGMA user_version;"` → Expected: `memory` then `3`

- [ ] **Step 7: Document the new tables in `docs/database/database-design.md`**

Add to Assumptions: `- 图库以“照片集合”组织：每张原图开启一个 photo_set，之后的作品与输出都带 photo_set_id；删除原图只清空 root_media_asset_id，集合在没有任何项时才删除。官方风格相册（album_origin=0）由相机的 style_key 自动归入，用户相册手动加入。版本见 PRAGMA user_version（当前为 3），改动需运行 python docs/database/verify_migrations.py。` Replace the `PRAGMA user_version（当前为 2）` sentence with `当前为 3`. Add a `photo_set`, `album`, `album_photo_set` section mirroring the column comments of Step 4, and add `photo_set_id` rows to the `media_asset` / `creative_work` tables and `style_key` to `camera_profile`.

- [ ] **Step 8: Commit**

```powershell
git add docs/database core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt
git commit -m "feat(db): schema v3 with photo sets and albums" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 2: Pure domain rules with unit tests

**Files:**
- Modify: `core/model/.../media/MediaAsset.kt`, `core/model/.../media/NewMediaAsset.kt`, `core/model/.../work/CreativeWork.kt`, `core/model/.../Limits.kt`
- Create: `core/model/.../photoset/PhotoSet.kt`, `photoset/PhotoSetItem.kt`, `photoset/PhotoSetSummary.kt`, `photoset/PhotoSetItems.kt`, `photoset/CaptureResult.kt`, `album/Album.kt`, `album/OfficialAlbumKey.kt`, `camera/RecreateRules.kt`
- Create: `core/common/src/main/kotlin/com/luma/core/common/TimeAgo.kt`
- Create: `core/image/src/main/kotlin/com/luma/core/image/SquareCrop.kt`; Modify `BitmapLoader.kt`
- Test: `core/model/src/test/kotlin/com/luma/core/model/{photoset/PhotoSetItemsTest,camera/RecreateRulesTest,Fixtures}.kt`, `core/common/src/test/kotlin/com/luma/core/common/TimeAgoTest.kt`, `core/image/src/test/kotlin/com/luma/core/image/SquareCropTest.kt`

**Interfaces:**
- Produces:
  - `MediaAsset(..., createdAt: Long, photoSetId: Long? = null)`; `NewMediaAsset(..., capturedAt: Long? = null, photoSetId: Long? = null)`; `CreativeWork(..., viewedAt: Long?, photoSetId: Long? = null)`; `Limits.ALBUM_NAME_MAX = 18`
  - `data class PhotoSet(id: Long, rootAssetId: Long?, coverAssetId: Long?, lastActivityAt: Long, createdAt: Long)`
  - `sealed interface PhotoSetItem { photoSetId: Long; createdAt: Long; key: String }` with `Original(asset: MediaAsset)` and `Creation(work: WorkWithAssets)`
  - `data class PhotoSetSummary(set: PhotoSet, previews: List<MediaAsset>, itemCount: Int, processing: Boolean, unseen: Boolean, latest: PhotoSetItem?)`
  - `object PhotoSetItems { fun order(original: MediaAsset?, works: List<WorkWithAssets>): List<PhotoSetItem>; fun primaryAsset(item: PhotoSetItem): MediaAsset?; fun summarize(set: PhotoSet, items: List<PhotoSetItem>): PhotoSetSummary; fun exportAssets(item: PhotoSetItem): List<MediaAsset> }`
  - `data class CaptureResult(setId: Long, workId: Long?)`
  - `data class Album(id: Long, key: String?, name: String?, isOfficial: Boolean, sortOrder: Int, setCount: Int)`; `object OfficialAlbumKey { STICKERS, GRIDS, LOOPS, TOON, ANIME, Y2K, CYBER, FILM, PIXEL; val all: List<String> }`
  - `object RecreateRules { fun canRecreate(camera: CameraProfile, source: MediaKind): Boolean }`
  - `sealed interface TimeAgo` + `fun timeAgo(nowMs: Long, thenMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeAgo`
  - `data class CropRect(left: Int, top: Int, size: Int)`; `object SquareCrop { fun center(width: Int, height: Int): CropRect }`; `BitmapLoader.cropSquare(src: Bitmap): Bitmap`

- [ ] **Step 1: Extend the existing models (defaults keep every caller compiling)**

`MediaAsset.kt` — add as the last property: `val photoSetId: Long? = null,`
`NewMediaAsset.kt` — add as the last property: `val photoSetId: Long? = null,`
`CreativeWork.kt` — add as the last property: `val photoSetId: Long? = null,`
`Limits.kt` — add `const val ALBUM_NAME_MAX = 18`

- [ ] **Step 2: Write the failing domain tests**

`core/model/src/test/kotlin/com/luma/core/model/Fixtures.kt`:

```kotlin
package com.luma.core.model

import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.CreativeWork
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets

fun asset(id: Long, createdAt: Long, kind: MediaKind = MediaKind.IMAGE, origin: OriginKind = OriginKind.CAMERA) = MediaAsset(
    id = id, kind = kind, origin = origin, storagePath = "p/$id", thumbnailPath = null, mimeType = "image/jpeg",
    widthPx = null, heightPx = null, durationMs = null, fileSizeBytes = null, capturedAt = null, createdAt = createdAt, photoSetId = 7,
)

fun work(
    id: Long,
    createdAt: Long,
    kind: WorkKind = WorkKind.AI_STILL,
    status: WorkStatus = WorkStatus.COMPLETED,
    inputs: List<MediaAsset> = emptyList(),
    outputs: List<MediaAsset> = emptyList(),
    viewedAt: Long? = 1,
) = WorkWithAssets(
    CreativeWork(
        id = id, kind = kind, status = status, cameraProfileId = 3, cameraNameSnapshot = null,
        cameraConfigSnapshotJson = "{}", parametersJson = "{}", errorMessage = null, attemptCount = 0,
        createdAt = createdAt, completedAt = null, viewedAt = viewedAt, photoSetId = 7,
    ),
    inputs, outputs,
)

fun camera(key: String, kind: CameraKind) = CameraProfile(
    id = 1, key = key, isUserCreated = false, kind = kind, name = key, description = null,
    baseProfileId = null, prompt = null, configJson = "{}", sortOrder = 0, isEnabled = true,
)
```

`core/model/src/test/kotlin/com/luma/core/model/photoset/PhotoSetItemsTest.kt`:

```kotlin
package com.luma.core.model.photoset

import com.luma.core.model.asset
import com.luma.core.model.work
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSetItemsTest {
    private val original = asset(1, createdAt = 100)

    @Test
    fun newestFirstWithProcessingOnTopAndOriginalLast() {
        val done = work(10, createdAt = 300, outputs = listOf(asset(11, 300)))
        val older = work(20, createdAt = 200, outputs = listOf(asset(21, 200)))
        val busy = work(30, createdAt = 150, status = WorkStatus.PROCESSING, inputs = listOf(original))
        val keys = PhotoSetItems.order(original, listOf(older, busy, done)).map { it.key }
        assertEquals(listOf("w30", "w10", "w20", "o1"), keys)
    }

    @Test
    fun primaryAssetUsesOutputsExceptForGridWhichUsesItsSquareInput() {
        val square = asset(5, 110)
        val grid = work(40, 120, kind = WorkKind.IMAGE_SPLIT, inputs = listOf(square), outputs = listOf(asset(41, 120), asset(42, 120)))
        val cutout = work(50, 130, inputs = listOf(original), outputs = listOf(asset(51, 130)))
        val pending = work(60, 140, status = WorkStatus.PROCESSING, inputs = listOf(original))
        assertEquals(5L, PhotoSetItems.primaryAsset(PhotoSetItem.Creation(grid))?.id)
        assertEquals(51L, PhotoSetItems.primaryAsset(PhotoSetItem.Creation(cutout))?.id)
        assertEquals(1L, PhotoSetItems.primaryAsset(PhotoSetItem.Creation(pending))?.id)
        assertEquals(1L, PhotoSetItems.primaryAsset(PhotoSetItem.Original(original))?.id)
    }

    @Test
    fun summaryFlagsProcessingAndUnseenAndKeepsThreeDistinctPreviews() {
        val set = PhotoSet(7, rootAssetId = 1, coverAssetId = null, lastActivityAt = 0, createdAt = 0)
        val unseen = work(10, 300, outputs = listOf(asset(11, 300)), viewedAt = null)
        val busy = work(20, 250, status = WorkStatus.PROCESSING, inputs = listOf(original))
        val seen = work(30, 200, outputs = listOf(asset(31, 200)))
        val summary = PhotoSetItems.summarize(set, PhotoSetItems.order(original, listOf(unseen, busy, seen)))
        assertEquals(4, summary.itemCount)
        assertTrue(summary.processing)
        assertTrue(summary.unseen)
        assertEquals(listOf(1L, 11L, 31L), summary.previews.map { it.id })
    }

    @Test
    fun emptySetSummarizesToNothing() {
        val set = PhotoSet(7, rootAssetId = null, coverAssetId = null, lastActivityAt = 0, createdAt = 0)
        val summary = PhotoSetItems.summarize(set, emptyList())
        assertEquals(0, summary.itemCount)
        assertTrue(summary.previews.isEmpty())
        assertFalse(summary.processing)
        assertNull(summary.latest)
    }

    @Test
    fun exportsOutputsForCreationsAndTheFileForOriginals() {
        val grid = work(40, 120, kind = WorkKind.IMAGE_SPLIT, inputs = listOf(asset(5, 110)), outputs = listOf(asset(41, 120), asset(42, 120)))
        assertEquals(listOf(41L, 42L), PhotoSetItems.exportAssets(PhotoSetItem.Creation(grid)).map { it.id })
        assertEquals(listOf(1L), PhotoSetItems.exportAssets(PhotoSetItem.Original(original)).map { it.id })
    }
}
```

`core/model/src/test/kotlin/com/luma/core/model/camera/RecreateRulesTest.kt`:

```kotlin
package com.luma.core.model.camera

import com.luma.core.model.camera
import com.luma.core.model.media.MediaKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecreateRulesTest {
    private val native = camera(BuiltInCameraKey.NATIVE, CameraKind.STANDARD)
    private val cutout = camera(BuiltInCameraKey.CUTOUT, CameraKind.AI)
    private val grid = camera(BuiltInCameraKey.NINE_GRID, CameraKind.SPLIT)
    private val gif = camera(BuiltInCameraKey.GIF, CameraKind.GIF)
    private val effect = camera("custom-1", CameraKind.EFFECT)

    @Test
    fun stillImagesAcceptCutoutGridAndEffects() {
        assertFalse(RecreateRules.canRecreate(native, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(grid, MediaKind.IMAGE))
        assertFalse(RecreateRules.canRecreate(gif, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(effect, MediaKind.IMAGE))
    }

    @Test
    fun videosAcceptCutoutGridAndGifButNotEffects() {
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.VIDEO))
        assertTrue(RecreateRules.canRecreate(grid, MediaKind.VIDEO))
        assertTrue(RecreateRules.canRecreate(gif, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(effect, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(native, MediaKind.VIDEO))
    }

    @Test
    fun gifsCannotBeRecreated() {
        listOf(native, cutout, grid, gif, effect).forEach { assertFalse(RecreateRules.canRecreate(it, MediaKind.GIF)) }
    }
}
```

`core/common/src/test/kotlin/com/luma/core/common/TimeAgoTest.kt`:

```kotlin
package com.luma.core.common

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeAgoTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private val now = at(2026, 11, 28, 15, 0)

    @Test
    fun bucketsRecentTimes() {
        assertEquals(TimeAgo.JustNow, timeAgo(now, now - 30_000, zone))
        assertEquals(TimeAgo.Minutes(5), timeAgo(now, now - 5 * 60_000, zone))
        assertEquals(TimeAgo.Hours(3), timeAgo(now, at(2026, 11, 28, 12, 0), zone))
    }

    @Test
    fun usesCalendarDaysForOlderTimes() {
        assertEquals(TimeAgo.Yesterday, timeAgo(now, at(2026, 11, 27, 23, 30), zone))
        assertEquals(TimeAgo.Weekday(DayOfWeek.MONDAY), timeAgo(now, at(2026, 11, 23, 9, 0), zone))
        assertEquals(TimeAgo.Date(LocalDate.of(2026, 11, 2)), timeAgo(now, at(2026, 11, 2, 9, 0), zone))
    }

    @Test
    fun futureTimesCountAsJustNow() {
        assertEquals(TimeAgo.JustNow, timeAgo(now, now + 10_000, zone))
    }
}
```

`core/image/src/test/kotlin/com/luma/core/image/SquareCropTest.kt`:

```kotlin
package com.luma.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class SquareCropTest {
    @Test
    fun portraitCropsTheVerticalCentre() {
        assertEquals(CropRect(left = 0, top = 891, size = 1458), SquareCrop.center(1458, 3240))
    }

    @Test
    fun landscapeCropsTheHorizontalCentre() {
        assertEquals(CropRect(left = 100, top = 0, size = 300), SquareCrop.center(500, 300))
    }

    @Test
    fun squareStaysWhole() {
        assertEquals(CropRect(0, 0, 640), SquareCrop.center(640, 640))
    }
}
```

- [ ] **Step 3: Run the tests and confirm they fail to compile**

Run: `.\gradlew.bat :core:model:test :core:common:test :core:image:testDebugUnitTest --console=plain`
Expected: FAIL with unresolved references (`PhotoSetItems`, `RecreateRules`, `timeAgo`, `SquareCrop`).

- [ ] **Step 4: Implement the domain types**

`core/model/.../photoset/PhotoSet.kt`:

```kotlin
package com.luma.core.model.photoset

/** One original (底稿) and everything created from it; outlives the original itself. */
data class PhotoSet(
    val id: Long,
    val rootAssetId: Long?,
    val coverAssetId: Long?,
    val lastActivityAt: Long,
    val createdAt: Long,
)
```

`photoset/PhotoSetItem.kt`:

```kotlin
package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkWithAssets

/** One page of a photo set: the original or one creation. */
sealed interface PhotoSetItem {
    val photoSetId: Long
    val createdAt: Long

    /** Stable key for lists and pagers. */
    val key: String

    data class Original(val asset: MediaAsset) : PhotoSetItem {
        override val photoSetId: Long get() = asset.photoSetId ?: 0L
        override val createdAt: Long get() = asset.createdAt
        override val key: String get() = "o${asset.id}"
    }

    data class Creation(val work: WorkWithAssets) : PhotoSetItem {
        override val photoSetId: Long get() = work.work.photoSetId ?: 0L
        override val createdAt: Long get() = work.work.createdAt
        override val key: String get() = "w${work.work.id}"
    }
}
```

`photoset/PhotoSetSummary.kt`:

```kotlin
package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset

/** What the gallery grid needs for one stacked card. */
data class PhotoSetSummary(
    val set: PhotoSet,
    /** Up to three primary images, newest first (front of the stack first). */
    val previews: List<MediaAsset>,
    val itemCount: Int,
    val processing: Boolean,
    val unseen: Boolean,
    val latest: PhotoSetItem?,
)
```

`photoset/CaptureResult.kt`:

```kotlin
package com.luma.core.model.photoset

/** A camera capture always creates a set; [workId] is set when a creation was started too. */
data class CaptureResult(val setId: Long, val workId: Long?)
```

`photoset/PhotoSetItems.kt`:

```kotlin
package com.luma.core.model.photoset

import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets

object PhotoSetItems {
    private const val PREVIEW_COUNT = 3

    /** Processing items first, then newest first; on equal times creations precede the original. */
    fun order(original: MediaAsset?, works: List<WorkWithAssets>): List<PhotoSetItem> {
        val items = works.map { PhotoSetItem.Creation(it) } + listOfNotNull(original?.let { PhotoSetItem.Original(it) })
        return items.sortedWith(
            compareByDescending<PhotoSetItem> { it.isBusy() }
                .thenByDescending { it.createdAt }
                .thenBy { if (it is PhotoSetItem.Original) 1 else 0 }
                .thenByDescending { it.key },
        )
    }

    /** Image used for covers and as the source of a re-creation. */
    fun primaryAsset(item: PhotoSetItem): MediaAsset? = when (item) {
        is PhotoSetItem.Original -> item.asset
        is PhotoSetItem.Creation -> {
            val w = item.work
            if (w.work.kind == WorkKind.IMAGE_SPLIT) w.inputs.firstOrNull() ?: w.outputs.firstOrNull()
            else w.outputs.firstOrNull() ?: w.inputs.firstOrNull()
        }
    }

    fun summarize(set: PhotoSet, items: List<PhotoSetItem>): PhotoSetSummary = PhotoSetSummary(
        set = set,
        previews = items.mapNotNull(::primaryAsset).distinctBy { it.id }.take(PREVIEW_COUNT),
        itemCount = items.size,
        processing = items.any { it.isBusy() },
        unseen = items.any { it is PhotoSetItem.Creation && it.work.isUnseen },
        latest = items.firstOrNull(),
    )

    /** Files written to the system gallery or shared for one item. */
    fun exportAssets(item: PhotoSetItem): List<MediaAsset> = when (item) {
        is PhotoSetItem.Original -> listOf(item.asset)
        is PhotoSetItem.Creation -> item.work.outputs
    }

    private fun PhotoSetItem.isBusy(): Boolean =
        this is PhotoSetItem.Creation && (work.work.status == WorkStatus.PROCESSING || work.work.status == WorkStatus.DRAFT)
}
```

`core/model/.../album/Album.kt`:

```kotlin
package com.luma.core.model.album

/** Official albums have a [key] and localized names; user albums have a [name]. */
data class Album(
    val id: Long,
    val key: String?,
    val name: String?,
    val isOfficial: Boolean,
    val sortOrder: Int,
    val setCount: Int,
)
```

`album/OfficialAlbumKey.kt`:

```kotlin
package com.luma.core.model.album

/** album_key values seeded by docs/database/schema.sql; also used as camera_profile.style_key. */
object OfficialAlbumKey {
    const val STICKERS = "stickers"
    const val GRIDS = "grids"
    const val LOOPS = "loops"
    const val TOON = "toon"
    const val ANIME = "anime"
    const val Y2K = "y2k"
    const val CYBER = "cyber"
    const val FILM = "film"
    const val PIXEL = "pixel"

    val all = listOf(STICKERS, GRIDS, LOOPS, TOON, ANIME, Y2K, CYBER, FILM, PIXEL)
}
```

`core/model/.../camera/RecreateRules.kt`:

```kotlin
package com.luma.core.model.camera

import com.luma.core.model.media.MediaKind

/** Which cameras the set page's dial offers for the current item. */
object RecreateRules {
    fun canRecreate(camera: CameraProfile, source: MediaKind): Boolean = when {
        source == MediaKind.GIF -> false
        camera.kind == CameraKind.GIF -> source == MediaKind.VIDEO
        camera.kind == CameraKind.SPLIT -> true
        camera.key == BuiltInCameraKey.CUTOUT -> true
        camera.kind == CameraKind.EFFECT -> source == MediaKind.IMAGE
        else -> false
    }
}
```

`core/common/src/main/kotlin/com/luma/core/common/TimeAgo.kt`:

```kotlin
package com.luma.core.common

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Language-neutral "how long ago" bucket; the UI turns it into short text like "2h" or "Mon". */
sealed interface TimeAgo {
    data object JustNow : TimeAgo
    data class Minutes(val count: Int) : TimeAgo
    data class Hours(val count: Int) : TimeAgo
    data object Yesterday : TimeAgo
    data class Weekday(val day: DayOfWeek) : TimeAgo
    data class Date(val date: LocalDate) : TimeAgo
}

fun timeAgo(nowMs: Long, thenMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeAgo {
    val diff = (nowMs - thenMs).coerceAtLeast(0)
    if (diff < 60_000) return TimeAgo.JustNow
    if (diff < 3_600_000) return TimeAgo.Minutes((diff / 60_000).toInt())
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = Instant.ofEpochMilli(thenMs).atZone(zone).toLocalDate()
    return when {
        day == today -> TimeAgo.Hours((diff / 3_600_000).toInt())
        day == today.minusDays(1) -> TimeAgo.Yesterday
        day.isAfter(today.minusDays(7)) -> TimeAgo.Weekday(day.dayOfWeek)
        else -> TimeAgo.Date(day)
    }
}
```

`core/image/src/main/kotlin/com/luma/core/image/SquareCrop.kt`:

```kotlin
package com.luma.core.image

data class CropRect(val left: Int, val top: Int, val size: Int)

object SquareCrop {
    /** Largest centred square inside a width x height image. */
    fun center(width: Int, height: Int): CropRect {
        val size = minOf(width, height)
        return CropRect((width - size) / 2, (height - size) / 2, size)
    }
}
```

Add to `BitmapLoader` (inside the object):

```kotlin
    /** Centre square of [src]; returns [src] itself when it is already square. */
    fun cropSquare(src: Bitmap): Bitmap {
        val r = SquareCrop.center(src.width, src.height)
        if (r.left == 0 && r.top == 0 && r.size == src.width && r.size == src.height) return src
        return Bitmap.createBitmap(src, r.left, r.top, r.size, r.size)
    }
```

- [ ] **Step 5: Run the tests and confirm they pass**

Run: `.\gradlew.bat :core:model:test :core:common:test :core:image:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`; reports show PhotoSetItemsTest 5, RecreateRulesTest 3, TimeAgoTest 3, SquareCropTest 3 tests, 0 failures.

- [ ] **Step 6: Commit**

```powershell
git add core/model core/common core/image
git commit -m "feat(model): photo set domain rules, time buckets and square crop" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 3: Remove the studios, reveal page and old gallery wiring

**Files:**
- Delete: `feature/reveal/`, `feature/studio-splitter/`, `feature/studio-gif/`, `feature/studio-video/`, `feature/gallery/.../OriginalDetailScreen.kt`, `feature/gallery/.../GalleryViewModel.kt`, `core/model/.../media/AssetWithWorkCount.kt`
- Modify: `settings.gradle.kts`, `app/build.gradle.kts`, `app/.../LumaNavHost.kt`, `feature/gallery/.../GalleryScreen.kt`, `feature/gallery/src/main/res/values*/strings.xml`
- Modify: `core/designsystem/.../Components.kt` (drop `AssetPickerGrid`), `core/designsystem/src/main/res/values*/strings.xml`
- Modify: `core/database/.../dao/CreativeWorkDao.kt`, `dao/MediaAssetDao.kt`, `core/data/.../repository/WorkRepository.kt`, `repository/MediaRepository.kt`
- Modify: `core/common/.../LumaError.kt`, `core/ui/.../LocalizedText.kt`, `core/ui/src/main/res/values*/strings.xml`

**Interfaces:**
- Produces: `GalleryScreen(graph: LumaGraph, onBack: () -> Unit)` placeholder (replaced in Task 7). `LumaError.ASSET_IN_USE` no longer exists. Camera `onWorkReady` now opens the gallery.

- [ ] **Step 1: Delete the modules and screens**

```powershell
git rm -r -q feature/reveal feature/studio-splitter feature/studio-gif feature/studio-video
git rm -q feature/gallery/src/main/kotlin/com/luma/feature/gallery/OriginalDetailScreen.kt feature/gallery/src/main/kotlin/com/luma/feature/gallery/GalleryViewModel.kt core/model/src/main/kotlin/com/luma/core/model/media/AssetWithWorkCount.kt
```

- [ ] **Step 2: Unregister them**

`settings.gradle.kts` feature include block becomes:

```kotlin
include(
    ":feature:camera",
    ":feature:gallery",
    ":feature:settings",
)
```

In `app/build.gradle.kts` remove the four lines `implementation(project(":feature:reveal"))`, `implementation(project(":feature:studio-splitter"))`, `implementation(project(":feature:studio-gif"))`, `implementation(project(":feature:studio-video"))`.

- [ ] **Step 3: Replace `GalleryScreen.kt` with a placeholder**

```kotlin
package com.luma.feature.gallery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LightGallerySurface
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.ui.R as UiR

/** Temporary shell while the photo-set gallery is rebuilt (Task 7 replaces it). */
@Composable
fun GalleryScreen(graph: LumaGraph, onBack: () -> Unit) {
    LightGallerySurface {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                Text("  " + stringResource(R.string.gallery_title), style = LumaType.PageTitle, color = LumaColors.InkLight)
            }
        }
    }
}
```

Replace both gallery string files with only the keys still used (`gallery_title`, plus the create-camera keys):

`feature/gallery/src/main/res/values/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="gallery_title">Gallery</string>

    <string name="create_camera_title">New camera</string>
    <string name="create_camera_base">Base camera</string>
    <string name="create_camera_name">Name</string>
    <string name="create_camera_name_hint">Up to %1$d characters</string>
    <string name="create_camera_desc">Description (optional)</string>
    <string name="create_camera_desc_hint">Describe the look in one line</string>
    <string name="create_camera_action">Create</string>
    <string name="create_camera_done">Camera created</string>
</resources>
```

`feature/gallery/src/main/res/values-zh/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="gallery_title">图库</string>

    <string name="create_camera_title">新建相机</string>
    <string name="create_camera_base">基础相机</string>
    <string name="create_camera_name">名称</string>
    <string name="create_camera_name_hint">最多 %1$d 个字</string>
    <string name="create_camera_desc">描述（可选）</string>
    <string name="create_camera_desc_hint">一句话说明风格</string>
    <string name="create_camera_action">创建</string>
    <string name="create_camera_done">相机已创建</string>
</resources>
```

- [ ] **Step 4: Trim navigation**

`LumaNavHost.kt`: `Routes` keeps only `CAMERA`, `GALLERY`, `CREATE_CAMERA`, `APP_INFO`; delete `ORIGINAL`, `REVEAL`, `SPLITTER`, `GIF`, `VIDEO`, `original()`, `reveal()` and their `composable` blocks plus imports of `RevealScreen`, studio screens, `OriginalDetailScreen`, `WorkKind`, `NavType`, `navArgument`. The camera and gallery destinations become:

```kotlin
        composable(Routes.CAMERA) {
            CameraScreen(
                graph = app,
                onOpenGallery = { nav.navigate(Routes.GALLERY) },
                onWorkReady = { nav.navigate(Routes.GALLERY) },
                onOpenAppInfo = { nav.navigate(Routes.APP_INFO) },
            )
        }
        composable(Routes.GALLERY) {
            GalleryScreen(graph = app, onBack = { nav.popBackStack() })
        }
```

- [ ] **Step 5: Drop data APIs only the removed screens used**

- `CreativeWorkDao`: delete `observeAll()`, `observeForOriginal()`, `updateParameters()`.
- `MediaAssetDao`: delete `getAll()`, `observeRecentOriginals()`, `observeByKinds()`, `referenceCount()`, `delete()`; remove the `AssetWithWorkCount` and `MediaKind` imports if unused.
- `WorkRepository`: delete `observeAll()`, `observeForOriginal()`, `createGif()`, `createSplit()`, `createFrames()`, the studio `enqueue(kind, json, inputs)` overload, `delete()`, `saveToGallery()`; remove now-unused imports (`FrameParams`, `OriginKind` only if unused, `WorkWithAssets` if unused).
- `MediaRepository`: delete `observeRecentOriginals()`, `observeByKinds()`, `delete()`; remove `AssetWithWorkCount`, `LumaError`, `ensure` imports.
- `LumaError`: remove `ASSET_IN_USE`.
- `core/ui/.../LocalizedText.kt`: remove the `LumaError.ASSET_IN_USE ->` branch; remove `error_asset_in_use` from both `core/ui` string files.
- `core/designsystem/.../Components.kt`: delete `AssetPickerGrid` and its imports (`LazyVerticalGrid`, `GridCells`, `items`, `border`, `MediaKind` if unused); delete both `core/designsystem/src/main/res/values*/strings.xml` files (no keys remain) — `git rm` them.

- [ ] **Step 6: Build and smoke test**

Run: `.\gradlew.bat installDebug --console=plain` → Expected: `BUILD SUCCESSFUL`, `Installed on 1 device.`
Run: `adb shell am start -n com.luma.app/.MainActivity` then tap the gallery icon → the placeholder title shows; `adb logcat -d -s AndroidRuntime:E` prints nothing.

- [ ] **Step 7: Commit**

```powershell
git add -A app core feature settings.gradle.kts
git commit -m "refactor(gallery): remove studios, reveal page and original detail" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 4: Photo-set data layer

**Files:**
- Create: `core/database/.../mapper/PhotoSetMapper.kt`, `mapper/AlbumMapper.kt`, `dao/WorkAssets.kt`, `dao/PhotoSetSql.kt`, `dao/PhotoSetDao.kt`, `dao/AlbumDao.kt`
- Modify: `mapper/MediaMapper.kt`, `mapper/CreativeWorkMapper.kt`, `dao/CreativeWorkDao.kt`, `dao/MediaAssetDao.kt`
- Modify: `core/model/.../work/NewWork.kt`
- Create: `core/data/.../repository/PhotoSetRepository.kt`, `repository/AlbumRepository.kt`
- Modify: `core/data/.../repository/MediaRepository.kt`, `repository/WorkRepository.kt`, `processor/WorkProcessor.kt`, `di/LumaGraph.kt`
- Modify: `app/.../LumaApplication.kt`, `feature/camera/.../CameraViewModel.kt`, `feature/camera/.../CameraScreen.kt`

**Interfaces:**
- Consumes: Task 1 tables; Task 2 `PhotoSet*`, `CaptureResult`, `RecreateRules`, `Album`, `BitmapLoader.cropSquare`, `Limits.ALBUM_NAME_MAX`.
- Produces:
  - `NewWork(photoSetId: Long, kind, status, cameraProfileId, cameraName, cameraConfigSnapshotJson = "{}", parametersJson = "{}")`
  - `PhotoSetDao`: `observeSummaries(albumId: Long?): Flow<List<PhotoSetSummary>>`, `observeItems(setId: Long): Flow<List<PhotoSetItem>>`, `createForOriginal(assetId: Long): Long`, `deleteOriginal(setId: Long): MediaAsset?`, `deleteSet(setId: Long): List<MediaAsset>`
  - `AlbumDao`: `observeAlbums(): Flow<List<Album>>`, `insertUser(name: String): Long`, `rename(albumId: Long, name: String)`, `deleteUser(albumId: Long)`, `addSet(albumId: Long, setId: Long)`, `removeSet(albumId: Long, setId: Long)`
  - `CreativeWorkDao.delete(workId: Long): List<MediaAsset>` (rows already removed; returns files to delete)
  - `PhotoSetRepository`: `observeSummaries(albumId: Long?)`, `observeItems(setId: Long)`, `deleteItem(item: PhotoSetItem)`, `deleteSet(setId: Long)`, `markViewed(item: PhotoSetItem)`
  - `AlbumRepository`: `observeAlbums()`, `create(name: String): LumaResult<Long>`, `rename(albumId: Long, name: String): LumaResult<Unit>`, `delete(albumId: Long)`, `addSet(albumId: Long, setId: Long)`, `removeSet(albumId: Long, setId: Long)`
  - `WorkRepository`: `finishPhoto(tempFile: File, camera: CameraProfile): LumaResult<CaptureResult>`, `finishVideo(tempFile: File): LumaResult<CaptureResult>`, `finishGifClip(tempFile: File, camera: CameraProfile, frames: List<Bitmap>, frameDelayMs: Int): LumaResult<CaptureResult>`, `recreate(item: PhotoSetItem, camera: CameraProfile): LumaResult<Long>`, plus existing `observe`, `observeBadge`, `get`, `markViewed`, `retry`, `recoverInterrupted`, `saveAllToGallery`, `shareIntent`
  - `MediaRepository.register(relativePath, kind, origin, mime, photoSetId: Long? = null, withThumbnail: Boolean = origin != OriginKind.GENERATED)`
  - `LumaGraph.photoSets: PhotoSetRepository`, `LumaGraph.albums: AlbumRepository`
  - `CameraViewModel.onPhoto(temp, camera, done: (CaptureResult?) -> Unit)`, `onVideo(temp, done: (CaptureResult?) -> Unit)`, `onGifClip(temp, camera, frames, frameDelayMs, done: (CaptureResult?) -> Unit)`

- [ ] **Step 1: Mappers**

`MediaMapper.kt`: append `, photo_set_id` to `MEDIA_COLS` and add `photoSetId = longOrNull(o + 12),` as the last constructor argument.
`CreativeWorkMapper.kt`: append `, photo_set_id` to `CREATIVE_WORK_COLS` and add `photoSetId = longOrNull(12),`.

`mapper/PhotoSetMapper.kt`:

```kotlin
package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.longOrNull
import com.luma.core.model.photoset.PhotoSet

internal const val PHOTO_SET_COLS = "photo_set_id, root_media_asset_id, cover_media_asset_id, last_activity_at, created_at"

internal fun SQLiteStatement.toPhotoSet() = PhotoSet(
    id = getLong(0), rootAssetId = longOrNull(1), coverAssetId = longOrNull(2),
    lastActivityAt = getLong(3), createdAt = getLong(4),
)
```

`mapper/AlbumMapper.kt`:

```kotlin
package com.luma.core.database.mapper

import androidx.sqlite.SQLiteStatement
import com.luma.core.database.sql.textOrNull
import com.luma.core.model.album.Album

/** Columns: album_id, album_key, album_origin, name, sort_order, set count. */
internal fun SQLiteStatement.toAlbum() = Album(
    id = getLong(0), key = textOrNull(1), isOfficial = getLong(2) == 0L, name = textOrNull(3),
    sortOrder = getLong(4).toInt(), setCount = getLong(5).toInt(),
)
```

- [ ] **Step 2: Shared work/set SQL helpers**

`dao/WorkAssets.kt`:

```kotlin
package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.mapper.CREATIVE_WORK_COLS
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.toCreativeWork
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.work.AssetRole
import com.luma.core.model.work.CreativeWork
import com.luma.core.model.work.WorkWithAssets

private val PREFIXED_MEDIA_COLS = MEDIA_COLS.split(", ").joinToString(", ") { "m.$it" }

internal fun SQLiteConnection.assetsOf(workId: Long, role: AssetRole): List<MediaAsset> = query(
    """SELECT $PREFIXED_MEDIA_COLS
       FROM creative_work_asset l JOIN media_asset m ON m.media_asset_id = l.media_asset_id
       WHERE l.creative_work_id = ? AND l.asset_role = ? ORDER BY l.position""",
    listOf(workId, role.code),
) { it.toMedia() }

internal fun SQLiteConnection.withAssets(w: CreativeWork) =
    WorkWithAssets(w, assetsOf(w.id, AssetRole.INPUT), assetsOf(w.id, AssetRole.OUTPUT))

internal fun SQLiteConnection.workById(id: Long): WorkWithAssets? =
    queryOne("SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE creative_work_id = ?", listOf(id)) { it.toCreativeWork() }
        ?.let { withAssets(it) }

internal fun SQLiteConnection.mediaById(id: Long): MediaAsset? =
    queryOne("SELECT $MEDIA_COLS FROM media_asset WHERE media_asset_id = ?", listOf(id)) { it.toMedia() }
```

`dao/PhotoSetSql.kt`:

```kotlin
package com.luma.core.database.dao

import androidx.sqlite.SQLiteConnection
import com.luma.core.database.mapper.CREATIVE_WORK_COLS
import com.luma.core.database.mapper.toCreativeWork
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.longOrNull
import com.luma.core.database.sql.query
import com.luma.core.database.sql.queryOne
import com.luma.core.database.sql.run
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems

internal fun SQLiteConnection.rootOf(setId: Long): Long? =
    queryOne("SELECT root_media_asset_id FROM photo_set WHERE photo_set_id = ?", listOf(setId)) { it.longOrNull(0) }

/** The set's original (if still there) and works, in display order. */
internal fun SQLiteConnection.setItems(setId: Long): List<PhotoSetItem> {
    val original = rootOf(setId)?.let { mediaById(it) }
    val works = query(
        "SELECT $CREATIVE_WORK_COLS FROM creative_work WHERE photo_set_id = ? ORDER BY created_at DESC, creative_work_id DESC",
        listOf(setId),
    ) { it.toCreativeWork() }.map { withAssets(it) }
    return PhotoSetItems.order(original, works)
}

internal fun SQLiteConnection.touchSet(setId: Long) =
    run("UPDATE photo_set SET last_activity_at = $NOW_SQL WHERE photo_set_id = ?", listOf(setId))

/** Re-derives the cached cover; removes the set and its album links once it has no items. */
internal fun SQLiteConnection.refreshSet(setId: Long) {
    val items = setItems(setId)
    if (items.isEmpty()) {
        run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(setId))
        run("DELETE FROM photo_set WHERE photo_set_id = ?", listOf(setId))
        return
    }
    val cover = PhotoSetItems.primaryAsset(items.first())?.id
    run("UPDATE photo_set SET cover_media_asset_id = ? WHERE photo_set_id = ?", listOf(cover, setId))
}
```

- [ ] **Step 3: `PhotoSetDao` and `AlbumDao`**

`dao/PhotoSetDao.kt`:

```kotlin
package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.MEDIA_COLS
import com.luma.core.database.mapper.PHOTO_SET_COLS
import com.luma.core.database.mapper.toMedia
import com.luma.core.database.mapper.toPhotoSet
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.flow.Flow

class PhotoSetDao(private val db: LumaDatabase) {
    /** Sets newest-activity first; [albumId] null means every set. */
    fun observeSummaries(albumId: Long?): Flow<List<PhotoSetSummary>> = db.observe { c ->
        val sets = if (albumId == null) {
            c.query("SELECT $PHOTO_SET_COLS FROM photo_set ORDER BY last_activity_at DESC, photo_set_id DESC") { it.toPhotoSet() }
        } else {
            val cols = PHOTO_SET_COLS.split(", ").joinToString(", ") { "s.$it" }
            c.query(
                """SELECT $cols FROM photo_set s JOIN album_photo_set m ON m.photo_set_id = s.photo_set_id
                   WHERE m.album_id = ? ORDER BY s.last_activity_at DESC, s.photo_set_id DESC""",
                listOf(albumId),
            ) { it.toPhotoSet() }
        }
        sets.map { PhotoSetItems.summarize(it, c.setItems(it.id)) }
    }

    fun observeItems(setId: Long): Flow<List<PhotoSetItem>> = db.observe { it.setItems(setId) }

    /** Starts a set rooted at a freshly saved original. */
    suspend fun createForOriginal(assetId: Long): Long = db.write { c ->
        val id = c.insert("INSERT INTO photo_set (root_media_asset_id, cover_media_asset_id) VALUES (?, ?)", listOf(assetId, assetId))
        c.run("UPDATE media_asset SET photo_set_id = ? WHERE media_asset_id = ?", listOf(id, assetId))
        id
    }

    /** Deletes only the original; works made from it stay in the set. Returns the asset whose file must go. */
    suspend fun deleteOriginal(setId: Long): MediaAsset? = db.write { c ->
        val rootId = c.rootOf(setId) ?: return@write null
        val asset = c.mediaById(rootId)
        c.run("DELETE FROM creative_work_asset WHERE media_asset_id = ?", listOf(rootId))
        c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(rootId))
        c.run("UPDATE photo_set SET root_media_asset_id = NULL WHERE photo_set_id = ?", listOf(setId))
        c.refreshSet(setId)
        asset
    }

    /** Deletes the whole set (original, works, outputs, album links). Returns the assets whose files must go. */
    suspend fun deleteSet(setId: Long): List<MediaAsset> = db.write { c ->
        val assets = c.query("SELECT $MEDIA_COLS FROM media_asset WHERE photo_set_id = ?", listOf(setId)) { it.toMedia() }
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id IN (SELECT creative_work_id FROM creative_work WHERE photo_set_id = ?)", listOf(setId))
        c.run("DELETE FROM creative_work_asset WHERE media_asset_id IN (SELECT media_asset_id FROM media_asset WHERE photo_set_id = ?)", listOf(setId))
        c.run("DELETE FROM creative_work WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM media_asset WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM album_photo_set WHERE photo_set_id = ?", listOf(setId))
        c.run("DELETE FROM photo_set WHERE photo_set_id = ?", listOf(setId))
        assets
    }
}
```

`dao/AlbumDao.kt`:

```kotlin
package com.luma.core.database.dao

import com.luma.core.database.LumaDatabase
import com.luma.core.database.mapper.toAlbum
import com.luma.core.database.sql.NOW_SQL
import com.luma.core.database.sql.insert
import com.luma.core.database.sql.query
import com.luma.core.database.sql.run
import com.luma.core.database.sql.scalarLong
import com.luma.core.model.album.Album
import kotlinx.coroutines.flow.Flow

class AlbumDao(private val db: LumaDatabase) {
    /** Official albums first (in seed order), then user albums; each with its set count. */
    fun observeAlbums(): Flow<List<Album>> = db.observe { c ->
        c.query(
            """SELECT a.album_id, a.album_key, a.album_origin, a.name, a.sort_order,
                 (SELECT COUNT(*) FROM album_photo_set m WHERE m.album_id = a.album_id)
               FROM album a ORDER BY a.album_origin, a.sort_order, a.album_id""",
        ) { it.toAlbum() }
    }

    suspend fun insertUser(name: String): Long = db.write { c ->
        val order = c.scalarLong("SELECT COALESCE(MAX(sort_order), 0) + 10 FROM album WHERE album_origin = 1")
        c.insert("INSERT INTO album (album_origin, name, sort_order) VALUES (1, ?, ?)", listOf(name, order))
    }

    suspend fun rename(albumId: Long, name: String) = db.write { c ->
        c.run("UPDATE album SET name = ? WHERE album_id = ? AND album_origin = 1", listOf(name, albumId))
    }

    /** Removes a user album and its memberships; the sets themselves stay. Official albums are kept. */
    suspend fun deleteUser(albumId: Long) = db.write { c ->
        c.run("DELETE FROM album_photo_set WHERE album_id IN (SELECT album_id FROM album WHERE album_id = ? AND album_origin = 1)", listOf(albumId))
        c.run("DELETE FROM album WHERE album_id = ? AND album_origin = 1", listOf(albumId))
    }

    suspend fun addSet(albumId: Long, setId: Long) = db.write { c ->
        c.run("INSERT OR IGNORE INTO album_photo_set (album_id, photo_set_id, added_at) VALUES (?, ?, $NOW_SQL)", listOf(albumId, setId))
    }

    suspend fun removeSet(albumId: Long, setId: Long) = db.write { c ->
        c.run("DELETE FROM album_photo_set WHERE album_id = ? AND photo_set_id = ?", listOf(albumId, setId))
    }
}
```

- [ ] **Step 4: Set-aware `CreativeWorkDao` and `MediaAssetDao`**

`core/model/.../work/NewWork.kt` becomes:

```kotlin
package com.luma.core.model.work

data class NewWork(
    val photoSetId: Long,
    val kind: WorkKind,
    val status: WorkStatus,
    val cameraProfileId: Long?,
    val cameraName: String?,
    val cameraConfigSnapshotJson: String = "{}",
    val parametersJson: String = "{}",
)
```

In `CreativeWorkDao`: delete the private `assetsOf` / `withAssets` (now in `WorkAssets.kt`), change every `assetsOf(c, x, r)` call to `c.assetsOf(x, r)` and every `withAssets(c, w)` to `c.withAssets(w)`, then replace `insert`, `complete` and `delete` with:

```kotlin
    suspend fun insert(w: NewWork, inputs: List<Long>): Long = db.write { c ->
        val id = c.insert(
            """INSERT INTO creative_work (work_kind, status, camera_profile_id, camera_name_snapshot,
               camera_config_snapshot_json, parameters_json, photo_set_id) VALUES (?,?,?,?,?,?,?)""",
            listOf(w.kind.code, w.status.code, w.cameraProfileId, w.cameraName, w.cameraConfigSnapshotJson, w.parametersJson, w.photoSetId),
        )
        inputs.forEachIndexed { i, a -> link(c, id, a, AssetRole.INPUT, i) }
        c.touchSet(w.photoSetId)
        c.refreshSet(w.photoSetId)
        id
    }

    /**
     * Replaces the outputs, marks the work completed, files the outputs into the work's set,
     * bumps the set to the top and adds it to the camera's official album, all in one transaction.
     */
    suspend fun complete(workId: Long, outputs: List<Long>) = db.write { c ->
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ? AND asset_role = ?", listOf(workId, AssetRole.OUTPUT.code))
        outputs.forEachIndexed { i, a -> link(c, workId, a, AssetRole.OUTPUT, i) }
        c.run(
            "UPDATE creative_work SET status = 2, error_message = NULL, completed_at = $NOW_SQL WHERE creative_work_id = ?",
            listOf(workId),
        )
        val setId = c.queryOne("SELECT photo_set_id FROM creative_work WHERE creative_work_id = ?", listOf(workId)) { it.longOrNull(0) }
            ?: return@write
        outputs.forEach { c.run("UPDATE media_asset SET photo_set_id = ? WHERE media_asset_id = ?", listOf(setId, it)) }
        c.touchSet(setId)
        c.run(
            """INSERT OR IGNORE INTO album_photo_set (album_id, photo_set_id, added_at)
               SELECT a.album_id, w.photo_set_id, $NOW_SQL FROM creative_work w
               JOIN camera_profile p ON p.camera_profile_id = w.camera_profile_id
               JOIN album a ON a.album_key = p.style_key
               WHERE w.creative_work_id = ?""",
            listOf(workId),
        )
        c.refreshSet(setId)
    }

    /**
     * Deletes a work, its outputs and generated inputs nobody else uses (e.g. a grid's square
     * crop). The set's original is never touched. Returns the deleted assets so files can go.
     */
    suspend fun delete(workId: Long): List<MediaAsset> = db.write { c ->
        val w = c.workById(workId) ?: return@write emptyList()
        c.run("DELETE FROM creative_work_asset WHERE creative_work_id = ?", listOf(workId))
        c.run("DELETE FROM creative_work WHERE creative_work_id = ?", listOf(workId))
        val setId = w.work.photoSetId
        val root = setId?.let { c.rootOf(it) }
        val orphans = (w.outputs + w.inputs.filter { it.origin == OriginKind.GENERATED })
            .distinctBy { it.id }
            .filter { it.id != root && c.scalarLong("SELECT COUNT(*) FROM creative_work_asset WHERE media_asset_id = ?", listOf(it.id)) == 0L }
        orphans.forEach { c.run("DELETE FROM media_asset WHERE media_asset_id = ?", listOf(it.id)) }
        setId?.let { c.refreshSet(it) }
        orphans
    }
```

Add imports: `com.luma.core.database.sql.longOrNull`, `com.luma.core.model.media.OriginKind`. `get()` / `observe()` become `db.read { c -> c.workById(id) }` / `db.observe { c -> c.workById(id) }`.

In `MediaAssetDao.insert` add the column:

```kotlin
    suspend fun insert(a: NewMediaAsset): Long = db.write { c ->
        c.insert(
            """INSERT INTO media_asset (media_kind, origin_kind, storage_path, thumbnail_path, mime_type,
               width_px, height_px, duration_ms, file_size_bytes, captured_at, photo_set_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
            listOf(a.kind.code, a.origin.code, a.storagePath, a.thumbnailPath, a.mimeType, a.widthPx, a.heightPx, a.durationMs, a.fileSizeBytes, a.capturedAt, a.photoSetId),
        )
    }
```

- [ ] **Step 5: Repositories**

`MediaRepository`: constructor becomes `class MediaRepository(private val dao: MediaAssetDao, private val store: LumaFileStore, private val sets: PhotoSetDao)`; `register` gains `photoSetId: Long? = null` after `mime` and passes `photoSetId = photoSetId` into `NewMediaAsset`; `importFromPicker` ends with:

```kotlin
        val asset = register(imported.relativePath, kind, OriginKind.PICKER, imported.mimeType)
        sets.createForOriginal(asset.id)
        dao.get(asset.id)!!
```

`core/data/.../repository/PhotoSetRepository.kt`:

```kotlin
package com.luma.core.data.repository

import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.database.dao.PhotoSetDao
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.storage.LumaFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PhotoSetRepository(
    private val sets: PhotoSetDao,
    private val works: CreativeWorkDao,
    private val store: LumaFileStore,
) {
    fun observeSummaries(albumId: Long?): Flow<List<PhotoSetSummary>> = sets.observeSummaries(albumId)
    fun observeItems(setId: Long): Flow<List<PhotoSetItem>> = sets.observeItems(setId)

    /** Deletes one item; deleting the original keeps everything made from it. */
    suspend fun deleteItem(item: PhotoSetItem) = withContext(Dispatchers.IO) {
        val gone = when (item) {
            is PhotoSetItem.Original -> listOfNotNull(sets.deleteOriginal(item.photoSetId))
            is PhotoSetItem.Creation -> works.delete(item.work.work.id)
        }
        removeFiles(gone)
    }

    suspend fun deleteSet(setId: Long) = withContext(Dispatchers.IO) { removeFiles(sets.deleteSet(setId)) }

    suspend fun markViewed(item: PhotoSetItem) {
        if (item is PhotoSetItem.Creation && item.work.isUnseen) works.markViewed(item.work.work.id)
    }

    private fun removeFiles(assets: List<MediaAsset>) = assets.forEach {
        store.delete(it.storagePath)
        store.delete(it.thumbnailPath)
    }
}
```

`core/data/.../repository/AlbumRepository.kt`:

```kotlin
package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.common.ensure
import com.luma.core.common.runLuma
import com.luma.core.database.dao.AlbumDao
import com.luma.core.model.Limits
import com.luma.core.model.album.Album
import kotlinx.coroutines.flow.Flow

class AlbumRepository(private val dao: AlbumDao) {
    fun observeAlbums(): Flow<List<Album>> = dao.observeAlbums()
    suspend fun create(name: String): LumaResult<Long> = runLuma { dao.insertUser(validName(name)) }
    suspend fun rename(albumId: Long, name: String): LumaResult<Unit> = runLuma { dao.rename(albumId, validName(name)) }
    suspend fun delete(albumId: Long) = dao.deleteUser(albumId)
    suspend fun addSet(albumId: Long, setId: Long) = dao.addSet(albumId, setId)
    suspend fun removeSet(albumId: Long, setId: Long) = dao.removeSet(albumId, setId)

    private fun validName(name: String): String {
        val trimmed = name.trim()
        ensure(trimmed.isNotEmpty(), LumaError.NAME_EMPTY)
        ensure(trimmed.length <= Limits.ALBUM_NAME_MAX, LumaError.NAME_TOO_LONG)
        return trimmed
    }
}
```

`WorkRepository` — constructor `class WorkRepository(private val dao: CreativeWorkDao, private val sets: PhotoSetDao, private val media: MediaRepository, private val store: LumaFileStore, private val exporter: MediaExporter, private val scheduler: WorkScheduler)`. Replace `finishPhoto`, `finishGifClip`, `finishVideo` and the camera `enqueue` with:

```kotlin
    /** Saves a still as a new photo set; every camera except the native one starts a creation from it. */
    suspend fun finishPhoto(tempFile: File, camera: CameraProfile): LumaResult<CaptureResult> = runLuma {
        withContext(Dispatchers.IO) {
            val original = saveOriginal(tempFile, "jpg", MediaKind.IMAGE, "image/jpeg")
            val setId = sets.createForOriginal(original.id)
            val workId = if (camera.kind == CameraKind.STANDARD) null else startCreation(setId, original, camera)
            CaptureResult(setId, workId)
        }
    }

    /** A long-press recording becomes a photo set whose original is the video. */
    suspend fun finishVideo(tempFile: File): LumaResult<CaptureResult> = runLuma {
        withContext(Dispatchers.IO) {
            val video = saveOriginal(tempFile, "mp4", MediaKind.VIDEO, "video/mp4")
            CaptureResult(sets.createForOriginal(video.id), null)
        }
    }

    /**
     * Keeps a GIF-camera clip as the set's original. When live preview [frames] were captured the
     * GIF is encoded right away; otherwise a background work extracts frames from the clip.
     */
    suspend fun finishGifClip(tempFile: File, camera: CameraProfile, frames: List<Bitmap>, frameDelayMs: Int): LumaResult<CaptureResult> = runLuma {
        withContext(Dispatchers.IO) {
            val video = saveOriginal(tempFile, "mp4", MediaKind.VIDEO, "video/mp4")
            val setId = sets.createForOriginal(video.id)
            val params = GifParams(listOf(video.id), fps = 1000 / frameDelayMs.coerceAtLeast(50), maxSide = 480, loop = true)
            val json = LumaJson.encodeToString(GifParams.serializer(), params)
            if (frames.size < 2) return@withContext CaptureResult(setId, enqueue(WorkKind.GIF, setId, camera, json, listOf(video.id)))

            val (gifRel, gifFile) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
            withContext(Dispatchers.Default) {
                gifFile.outputStream().buffered().use { os ->
                    val enc = GifEncoder(os, frames[0].width, frames[0].height, loop = true)
                    frames.forEach { enc.addFrame(it, frameDelayMs) }
                    enc.finish()
                }
            }
            val gif = media.register(gifRel, MediaKind.GIF, OriginKind.GENERATED, "image/gif", photoSetId = setId, withThumbnail = false)
            val id = dao.insert(NewWork(setId, WorkKind.GIF, WorkStatus.COMPLETED, camera.id, camera.name, camera.configJson, json), listOf(video.id))
            dao.complete(id, listOf(gif.id))
            CaptureResult(setId, id)
        }
    }

    /** Re-creates [item] with [camera]; the result joins the same set as its newest item. */
    suspend fun recreate(item: PhotoSetItem, camera: CameraProfile): LumaResult<Long> = runLuma {
        withContext(Dispatchers.IO) {
            val source = PhotoSetItems.primaryAsset(item) ?: fail(LumaError.NO_SOURCE)
            ensure(RecreateRules.canRecreate(camera, source.kind), LumaError.UNSUPPORTED_WORK)
            startCreation(item.photoSetId, source, camera)
        }
    }

    private suspend fun startCreation(setId: Long, source: MediaAsset, camera: CameraProfile): Long = when {
        camera.kind == CameraKind.SPLIT -> {
            val square = squareCopy(source, setId)
            val layout = runCatching { LumaJson.parseToJsonElement(camera.configJson).jsonObject }.getOrNull()
            val params = SplitParams(
                square.id,
                rows = layout?.get("rows")?.jsonPrimitive?.intOrNull ?: 3,
                columns = layout?.get("columns")?.jsonPrimitive?.intOrNull ?: 3,
            )
            enqueue(WorkKind.IMAGE_SPLIT, setId, camera, LumaJson.encodeToString(SplitParams.serializer(), params), listOf(square.id))
        }
        camera.kind == CameraKind.GIF -> {
            val params = GifParams(listOf(source.id), fps = 10, maxSide = 480, loop = true)
            enqueue(WorkKind.GIF, setId, camera, LumaJson.encodeToString(GifParams.serializer(), params), listOf(source.id))
        }
        camera.key == BuiltInCameraKey.CUTOUT ->
            enqueue(WorkKind.AI_STILL, setId, camera, LumaJson.encodeToString(CutoutParams.serializer(), CutoutParams(source.id)), listOf(source.id))
        camera.kind == CameraKind.EFFECT -> enqueue(WorkKind.CAMERA_PHOTO, setId, camera, "{}", listOf(source.id))
        else -> fail(LumaError.UNSUPPORTED_WORK)
    }

    /** Centre square of [source] (first frame for videos), stored in the same set as a generated file. */
    private suspend fun squareCopy(source: MediaAsset, setId: Long): MediaAsset {
        val file = media.file(source)
        val bitmap = if (source.kind == MediaKind.VIDEO) {
            VideoFrames.extract(file, listOf(0L), 4096).firstOrNull() ?: fail(LumaError.NO_FRAMES)
        } else {
            BitmapLoader.load(file, 4096)
        }
        val (rel, out) = store.newFile(StoreDir.OUTPUTS, "jpg", "sq_")
        BitmapLoader.saveJpeg(BitmapLoader.cropSquare(bitmap), out)
        return media.register(rel, MediaKind.IMAGE, OriginKind.GENERATED, "image/jpeg", photoSetId = setId, withThumbnail = false)
    }

    private suspend fun saveOriginal(tempFile: File, ext: String, kind: MediaKind, mime: String): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.ORIGINALS, ext, "cam_")
        tempFile.copyTo(file, overwrite = false)
        tempFile.delete()
        return media.register(rel, kind, OriginKind.CAMERA, mime)
    }

    private suspend fun enqueue(kind: WorkKind, setId: Long, camera: CameraProfile, json: String, inputs: List<Long>): Long {
        val id = dao.insert(NewWork(setId, kind, WorkStatus.PROCESSING, camera.id, camera.name, camera.configJson, json), inputs)
        scheduler.enqueue(id)
        return id
    }
```

Remove the `EffectConfig`/`EffectRenderer` imports (effects now render in the processor); add imports `com.luma.core.common.LumaError`, `com.luma.core.common.ensure`, `com.luma.core.common.fail`, `com.luma.core.database.dao.PhotoSetDao`, `com.luma.core.media.VideoFrames`, `com.luma.core.model.camera.RecreateRules`, `com.luma.core.model.photoset.CaptureResult`, `com.luma.core.model.photoset.PhotoSetItem`, `com.luma.core.model.photoset.PhotoSetItems`.

- [ ] **Step 6: Processor writes outputs into the set and renders cutouts/effects from any source**

Replace `core/data/.../processor/WorkProcessor.kt` with:

```kotlin
package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.common.LumaError
import com.luma.core.common.ensure
import com.luma.core.common.fail
import com.luma.core.common.lumaError
import com.luma.core.data.repository.MediaRepository
import com.luma.core.database.dao.CreativeWorkDao
import com.luma.core.image.BitmapLoader
import com.luma.core.image.BitmapSplitter
import com.luma.core.image.EffectRenderer
import com.luma.core.image.PortraitCutout
import com.luma.core.media.GifEncoder
import com.luma.core.media.VideoFrames
import com.luma.core.model.LumaJson
import com.luma.core.model.camera.EffectConfig
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.media.OriginKind
import com.luma.core.model.work.CutoutParams
import com.luma.core.model.work.FrameParams
import com.luma.core.model.work.GifParams
import com.luma.core.model.work.SplitParams
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.model.work.WorkWithAssets
import com.luma.core.storage.LumaFileStore
import com.luma.core.storage.StoreDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Runs background creations and writes their status and outputs (into the work's set) through the DAO. */
class WorkProcessor(
    private val dao: CreativeWorkDao,
    private val media: MediaRepository,
    private val store: LumaFileStore,
) {
    /** Returns true when the work ended in a terminal state (completed or failed). */
    suspend fun process(workId: Long): Boolean = withContext(Dispatchers.Default) {
        val w = dao.get(workId) ?: return@withContext true
        if (w.work.status == WorkStatus.COMPLETED) return@withContext true
        val created = mutableListOf<MediaAsset>()
        try {
            val outputs = when (w.work.kind) {
                WorkKind.GIF -> listOf(buildGif(w))
                WorkKind.IMAGE_SPLIT -> split(w)
                WorkKind.VIDEO_FRAMES -> frames(w)
                WorkKind.AI_STILL -> listOf(cutout(w))
                WorkKind.CAMERA_PHOTO -> listOf(effect(w))
                else -> fail(LumaError.UNSUPPORTED_WORK)
            }
            created += outputs
            dao.complete(workId, outputs.map { it.id })
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            created.forEach { removeFile(it) }
            throw e
        } catch (e: Throwable) {
            created.forEach { removeFile(it) }
            dao.markFailed(workId, e.lumaError.name)
        }
        true
    }

    private fun removeFile(asset: MediaAsset) = store.delete(asset.storagePath)

    private suspend fun output(w: WorkWithAssets, relPath: String, kind: MediaKind, mime: String) =
        media.register(relPath, kind, OriginKind.GENERATED, mime, photoSetId = w.work.photoSetId, withThumbnail = false)

    /** A still from [asset]: the image itself or a video's first frame. */
    private fun still(asset: MediaAsset, maxSide: Int): Bitmap = if (asset.kind == MediaKind.VIDEO) {
        VideoFrames.extract(media.file(asset), listOf(0L), maxSide).firstOrNull() ?: fail(LumaError.NO_FRAMES)
    } else {
        BitmapLoader.load(media.file(asset), maxSide)
    }

    private suspend fun buildGif(w: WorkWithAssets): MediaAsset {
        val p = LumaJson.decodeFromString(GifParams.serializer(), w.work.parametersJson)
        val inputs = w.inputs
        ensure(inputs.isNotEmpty(), LumaError.NO_SOURCE)
        val frames = mutableListOf<Bitmap>()
        val fps = p.fps.coerceIn(1, 20)
        val delay = (1000f / fps / p.speed.coerceIn(0.25f, 4f)).toInt()
        val first = inputs.first()
        if (first.kind == MediaKind.VIDEO) {
            val info = VideoFrames.info(media.file(first))
            val end = if (p.endMs > 0) minOf(p.endMs, info.durationMs) else info.durationMs
            val times = VideoFrames.intervalTimes(p.startMs, end, 1000L / fps, maxCount = 60)
            frames += VideoFrames.extract(media.file(first), times, p.maxSide)
        } else {
            inputs.take(40).forEach { frames += BitmapLoader.load(media.file(it), p.maxSide) }
        }
        ensure(frames.isNotEmpty(), LumaError.NO_FRAMES)
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "gif", "gif_")
        file.outputStream().buffered().use { os ->
            val enc = GifEncoder(os, frames[0].width, frames[0].height, p.loop)
            frames.forEach { enc.addFrame(it, delay) }
            enc.finish()
        }
        return output(w, rel, MediaKind.GIF, "image/gif")
    }

    private suspend fun split(w: WorkWithAssets): List<MediaAsset> {
        val p = LumaJson.decodeFromString(SplitParams.serializer(), w.work.parametersJson)
        val source = w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val src = BitmapLoader.load(media.file(source), 4096)
        val tiles = BitmapSplitter.split(src, p.rows.coerceIn(1, 9), p.columns.coerceIn(1, 9), p.rowWeights, p.columnWeights)
        return tiles.map { saveJpeg(w, it, "tile_") }
    }

    private suspend fun frames(w: WorkWithAssets): List<MediaAsset> {
        val p = LumaJson.decodeFromString(FrameParams.serializer(), w.work.parametersJson)
        val video = media.file(w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE))
        val info = VideoFrames.info(video)
        val end = if (p.endMs > 0) minOf(p.endMs, info.durationMs) else info.durationMs
        val times = when (p.mode) {
            "timepoints" -> p.timesMs
            "sequence" -> {
                val n = p.count.coerceIn(2, 30)
                List(n) { i -> p.startMs + (end - p.startMs) * i / (n - 1) }
            }
            else -> VideoFrames.intervalTimes(p.startMs, end, p.intervalMs)
        }
        val bitmaps = VideoFrames.extract(video, times)
        ensure(bitmaps.isNotEmpty(), LumaError.NO_FRAMES)
        return bitmaps.map { saveJpeg(w, it, "frame_") }
    }

    private suspend fun cutout(w: WorkWithAssets): MediaAsset {
        val p = LumaJson.decodeFromString(CutoutParams.serializer(), w.work.parametersJson)
        val source = w.inputs.firstOrNull { it.id == p.sourceAssetId } ?: w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val cut = PortraitCutout.cut(still(source, 2048))
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "png", "cut_")
        BitmapLoader.savePng(cut, file)
        return output(w, rel, MediaKind.IMAGE, "image/png")
    }

    private suspend fun effect(w: WorkWithAssets): MediaAsset {
        val source = w.inputs.firstOrNull() ?: fail(LumaError.NO_SOURCE)
        val rendered = EffectRenderer.apply(still(source, 3072), EffectConfig.parse(w.work.cameraConfigSnapshotJson))
        return saveJpeg(w, rendered, "fx_")
    }

    private suspend fun saveJpeg(w: WorkWithAssets, bmp: Bitmap, prefix: String): MediaAsset {
        val (rel, file) = store.newFile(StoreDir.OUTPUTS, "jpg", prefix)
        BitmapLoader.saveJpeg(bmp, file)
        return output(w, rel, MediaKind.IMAGE, "image/jpeg")
    }
}
```

- [ ] **Step 7: Graph and app wiring**

`LumaGraph.kt` adds:

```kotlin
    val photoSets: PhotoSetRepository
    val albums: AlbumRepository
```

`LumaApplication.onCreate` dependency section becomes:

```kotlin
        val db = LumaDatabase.open(this)
        store = LumaFileStore(this)
        val mediaDao = MediaAssetDao(db)
        val workDao = CreativeWorkDao(db)
        val setDao = PhotoSetDao(db)
        media = MediaRepository(mediaDao, store, setDao)
        cameras = CameraRepository(CameraProfileDao(db))
        works = WorkRepository(workDao, setDao, media, store, MediaExporter(this), WorkManagerScheduler(this))
        photoSets = PhotoSetRepository(setDao, workDao, store)
        albums = AlbumRepository(AlbumDao(db))
        WorkerDependencies.processor = WorkProcessor(workDao, media, store)
```

with matching `override lateinit var photoSets: PhotoSetRepository` / `override lateinit var albums: AlbumRepository` (`private set`) and imports.

- [ ] **Step 8: Keep the camera compiling with `CaptureResult`**

`CameraViewModel`:

```kotlin
    fun onPhoto(temp: File, camera: CameraProfile, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch { done((graph.works.finishPhoto(temp, camera) as? LumaResult.Ok)?.value) }
    }

    fun onVideo(temp: File, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch { done((graph.works.finishVideo(temp) as? LumaResult.Ok)?.value) }
    }

    fun onGifClip(temp: File, camera: CameraProfile, frames: List<Bitmap>, frameDelayMs: Int, done: (CaptureResult?) -> Unit) {
        viewModelScope.launch {
            val result = graph.works.finishGifClip(temp, camera, frames, frameDelayMs)
            frames.forEach { it.recycle() }
            done((result as? LumaResult.Ok)?.value)
        }
    }
```

`CameraScreen`: change `onCaptured(id: Long?, cam: CameraProfile)` to `onCaptured(result: CaptureResult?, cam: CameraProfile)`:

```kotlin
    fun onCaptured(result: CaptureResult?, cam: CameraProfile) {
        when {
            result == null -> toast.show(ctx.getString(R.string.camera_save_failed))
            result.workId != null -> {
                val name = cam.localizedName(ctx)
                toast.show(ctx.getString(R.string.camera_generating, name))
                pendingWork = result.workId to name
            }
            else -> onWorkReady(result.setId)
        }
    }
```

and the long-press finalize branch becomes `else -> vm.onVideo(temp) { r -> if (r != null) onWorkReady(r.setId) else toast.show(ctx.getString(R.string.camera_save_failed)) }`. In the `pendingWork` effect, change `WorkStatus.COMPLETED -> onWorkReady(id)` to `WorkStatus.COMPLETED -> Unit` (the gallery badge announces it; Task 6 replaces this with the genie).

- [ ] **Step 8b: Clean up orphan files at startup (spec §9)**

`MediaAssetDao` adds:

```kotlin
    /** Every file path the library still references (originals, outputs, thumbnails). */
    suspend fun knownPaths(): Set<String> = db.read { c ->
        c.query("SELECT storage_path, thumbnail_path FROM media_asset") { listOfNotNull(it.getText(0), it.textOrNull(1)) }
            .flatten().toSet()
    }
```

(import `com.luma.core.database.sql.textOrNull`). `LumaFileStore` adds:

```kotlin
    /** Relative paths of stored files last modified more than [minAgeMs] ago. */
    fun storedFiles(minAgeMs: Long): List<String> {
        val cutoff = System.currentTimeMillis() - minAgeMs
        return listOf(StoreDir.ORIGINALS, StoreDir.OUTPUTS, StoreDir.THUMBNAILS).flatMap { dir ->
            File(root, dir.dir).listFiles().orEmpty()
                .filter { it.isFile && it.lastModified() < cutoff }
                .map { "${dir.dir}/${it.name}" }
        }
    }
```

`MediaRepository` adds:

```kotlin
    /** Deletes files no record points to (e.g. left over when a delete was interrupted). Recent files are skipped. */
    suspend fun cleanOrphanFiles() = withContext(Dispatchers.IO) {
        val known = dao.knownPaths()
        store.storedFiles(minAgeMs = 3_600_000).filterNot { it in known }.forEach(store::delete)
    }
```

`LumaApplication` startup block becomes:

```kotlin
        appScope.launch {
            store.clearTemp()
            works.recoverInterrupted()
            media.cleanOrphanFiles()
        }
```

- [ ] **Step 9: Build, install, verify on device**

Run: `.\gradlew.bat installDebug --console=plain` → `BUILD SUCCESSFUL`.
Launch, take one native photo and one cutout photo, then pull the DB (binary-safe) and inspect:

```powershell
$d="$env:TEMP\lumadb"; New-Item -ItemType Directory -Force $d | Out-Null
foreach($f in 'luma.db','luma.db-wal','luma.db-shm'){ cmd /c "adb exec-out run-as com.luma.app cat databases/$f > `"$d\$f`"" }
python -c "import sqlite3,os;c=sqlite3.connect(os.path.join(os.environ['TEMP'],'lumadb','luma.db'));print(c.execute('PRAGMA user_version').fetchone());print(c.execute('SELECT photo_set_id, root_media_asset_id, cover_media_asset_id FROM photo_set ORDER BY 1 DESC LIMIT 3').fetchall());print(c.execute('SELECT creative_work_id, work_kind, status, photo_set_id FROM creative_work ORDER BY 1 DESC LIMIT 3').fetchall());print(c.execute('SELECT * FROM album_photo_set').fetchall())"
```

Expected: `(3,)`; two new sets (native: root = cover, no work; cutout: one `work_kind=1` work with the same `photo_set_id`, `status=2` after a few seconds); `album_photo_set` contains `(1, <cutout set id>, …)`.

- [ ] **Step 10: Commit**

```powershell
git add -A core app feature/camera
git commit -m "feat(data): photo sets, albums and re-creation in the data layer" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 5: Design-system stickers, badges, genie and animated image loading

**Files:**
- Create: `core/designsystem/src/main/res/drawable-nodpi/sticker_*.webp` (12 files)
- Create: `core/designsystem/.../Sticker.kt`, `Badges.kt`, `Checkerboard.kt`, `GenieMath.kt`, `GenieOverlay.kt`, `LumaImageLoader.kt`
- Modify: `core/designsystem/.../Color.kt`, `app/build.gradle.kts`, `app/.../LumaApplication.kt`
- Test: `core/designsystem/src/test/kotlin/com/luma/core/designsystem/GenieMathTest.kt`

**Interfaces:**
- Produces:
  - `enum class Sticker { AlbumAll, AlbumStickers, AlbumGrids, AlbumLoops, AlbumToon, AlbumAnime, AlbumY2k, AlbumCyber, AlbumFilm, AlbumPixel, AlbumNew, BadgeNew }` and `@Composable fun StickerImage(sticker: Sticker, modifier: Modifier = Modifier, contentDescription: String? = null)`
  - `@Composable fun NewBadge(modifier: Modifier = Modifier, badgeSize: Dp = 30.dp)`, `@Composable fun BusyBadge(modifier: Modifier = Modifier, badgeSize: Dp = 24.dp)`
  - `@Composable fun Checkerboard(modifier: Modifier, dark: Boolean = true)`
  - `data class GenieBox(left: Float, top: Float, width: Float, height: Float)`; `object GenieMath { COLS = 10; ROWS = 24; fun mesh(t: Float, from: GenieBox, to: GenieBox, cols: Int = COLS, rows: Int = ROWS): FloatArray; fun ease(t: Float): Float }`
  - `class GenieState { var target: GenieBox?; val targetScale: Float; suspend fun play(image: Bitmap, from: GenieBox); suspend fun bounce() }`, `@Composable fun rememberGenieState(): GenieState`, `@Composable fun GenieOverlay(state: GenieState, modifier: Modifier = Modifier)`
  - `fun lumaImageLoader(context: PlatformContext): ImageLoader`
  - `LumaColors`: `PopViolet`, `PopPurple`, `PopMagenta`, `PopCoral`, `PopOrange`, `PopSunny`, `PopGradient: List<Color>`, `GalleryPaper`, `NightTop`, `NightMid`, `NightBottom`

- [ ] **Step 1: Write the failing genie test**

`core/designsystem/src/test/kotlin/com/luma/core/designsystem/GenieMathTest.kt`:

```kotlin
package com.luma.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenieMathTest {
    private val from = GenieBox(0f, 0f, 1080f, 2400f)
    private val to = GenieBox(36f, 100f, 122f, 122f)

    private fun row(mesh: FloatArray, r: Int, cols: Int = GenieMath.COLS): List<Pair<Float, Float>> =
        (0..cols).map { c -> val i = (r * (cols + 1) + c) * 2; mesh[i] to mesh[i + 1] }

    @Test
    fun startsAsTheSourceRectangle() {
        val mesh = GenieMath.mesh(0f, from, to)
        assertEquals(0f to 0f, row(mesh, 0).first())
        assertEquals(1080f to 2400f, row(mesh, GenieMath.ROWS).last())
    }

    @Test
    fun endsInsideTheTargetIcon() {
        val mesh = GenieMath.mesh(1f, from, to)
        for (i in mesh.indices step 2) {
            assertTrue(mesh[i] in 35.9f..158.1f)
            assertTrue(mesh[i + 1] in 99.9f..222.1f)
        }
    }

    @Test
    fun narrowsTheEdgeNearTheTargetFirst() {
        val mesh = GenieMath.mesh(0.45f, from, to)
        val top = row(mesh, 0).let { it.last().first - it.first().first }
        val bottom = row(mesh, GenieMath.ROWS).let { it.last().first - it.first().first }
        assertTrue("top $top should be narrower than bottom $bottom", top < bottom)
    }
}
```

- [ ] **Step 2: Run it and confirm it fails**

Run: `.\gradlew.bat :core:designsystem:testDebugUnitTest --console=plain`
Expected: FAIL with `Unresolved reference 'GenieBox'`.

- [ ] **Step 3: Convert the generated stickers into resources**

The transparent stickers were produced during design in the session folder. Convert to WebP (max 256 px):

```powershell
$src = 'c:\Users\jfeng2048\.copilot\session-state\fc33de06-08f0-402c-89c5-a9286bd1b822\files\stickers'
$dst = 'core\designsystem\src\main\res\drawable-nodpi'
New-Item -ItemType Directory -Force $dst | Out-Null
python -c "import sys,glob,os;from PIL import Image;[ (lambda im,n: (im.thumbnail((256,256)), im.save(os.path.join(sys.argv[2],'sticker_'+n+'.webp'),'WEBP',quality=90,method=6)))(Image.open(p).convert('RGBA'),os.path.splitext(os.path.basename(p))[0]) for p in glob.glob(os.path.join(sys.argv[1],'*.png'))]" $src $dst
Get-ChildItem $dst | Select-Object Name, Length
```

Expected 12 files: `sticker_album_{all,stickers,grids,loops,toon,anime,y2k,cyber,film,pixel,new}.webp`, `sticker_badge_new.webp`.

- [ ] **Step 4: Colours**

Append to `LumaColors` in `Color.kt`:

```kotlin
    // Sticker-pop palette taken from the launcher icon.
    val PopViolet = Color(0xFF5814F7)
    val PopPurple = Color(0xFFAF10F5)
    val PopMagenta = Color(0xFFF51CAF)
    val PopCoral = Color(0xFFFC5C55)
    val PopOrange = Color(0xFFFB820F)
    val PopSunny = Color(0xFFFCB905)
    val PopGradient = listOf(PopViolet, PopPurple, PopMagenta, PopCoral, PopOrange, PopSunny)
    val GalleryPaper = Color(0xFFF6F3FF)
    val NightTop = Color(0xFF3B1A8F)
    val NightMid = Color(0xFF14102A)
    val NightBottom = Color(0xFF08070F)
```

- [ ] **Step 5: Stickers, badges, checkerboard**

`Sticker.kt`:

```kotlin
package com.luma.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/** Sticker-style artwork generated to match the launcher icon; replace the webp files to restyle. */
enum class Sticker(@DrawableRes val res: Int) {
    AlbumAll(R.drawable.sticker_album_all),
    AlbumStickers(R.drawable.sticker_album_stickers),
    AlbumGrids(R.drawable.sticker_album_grids),
    AlbumLoops(R.drawable.sticker_album_loops),
    AlbumToon(R.drawable.sticker_album_toon),
    AlbumAnime(R.drawable.sticker_album_anime),
    AlbumY2k(R.drawable.sticker_album_y2k),
    AlbumCyber(R.drawable.sticker_album_cyber),
    AlbumFilm(R.drawable.sticker_album_film),
    AlbumPixel(R.drawable.sticker_album_pixel),
    AlbumNew(R.drawable.sticker_album_new),
    BadgeNew(R.drawable.sticker_badge_new),
}

@Composable
fun StickerImage(sticker: Sticker, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Image(painterResource(sticker.res), contentDescription, modifier, contentScale = ContentScale.Fit)
}
```

`Badges.kt`:

```kotlin
package com.luma.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** "Something new" marker: the winking mascot, wobbling. */
@Composable
fun NewBadge(modifier: Modifier = Modifier, badgeSize: Dp = 30.dp) {
    val tilt by rememberInfiniteTransition(label = "newBadge")
        .animateFloat(-6f, 8f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "newBadgeTilt")
    StickerImage(
        Sticker.BadgeNew,
        modifier.size(badgeSize).graphicsLayer {
            rotationZ = tilt
            val s = 1f + (tilt + 6f) / 14f * 0.15f
            scaleX = s
            scaleY = s
        },
    )
}

/** "Still generating" marker: a spinning rainbow disc with a white rim. */
@Composable
fun BusyBadge(modifier: Modifier = Modifier, badgeSize: Dp = 24.dp) {
    val angle by rememberInfiniteTransition(label = "busyBadge")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "busyAngle")
    Canvas(modifier.size(badgeSize)) {
        rotate(angle) { drawCircle(Brush.sweepGradient(LumaColors.PopGradient + LumaColors.PopViolet)) }
        drawCircle(Color.White, style = Stroke(2.5.dp.toPx()))
        drawCircle(Color.White, radius = size.minDimension / 7f)
    }
}
```

`Checkerboard.kt`:

```kotlin
package com.luma.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Transparency backdrop for cutout PNGs. */
@Composable
fun Checkerboard(modifier: Modifier, dark: Boolean = true) {
    val a = if (dark) Color(0xFF2A2C31) else Color(0xFFECEDF1)
    val b = if (dark) Color(0xFF3A3D44) else Color(0xFFFFFFFF)
    Canvas(modifier) {
        val cell = 12.dp.toPx()
        drawRect(a)
        var y = 0
        while (y * cell < size.height) {
            var x = y % 2
            while (x * cell < size.width) {
                drawRect(b, Offset(x * cell, y * cell), Size(cell, cell))
                x += 2
            }
            y++
        }
    }
}
```

- [ ] **Step 6: Genie math and overlay**

`GenieMath.kt`:

```kotlin
package com.luma.core.designsystem

import kotlin.math.pow

data class GenieBox(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * macOS-style "genie" minimise as a bitmap mesh: rows near the target start collapsing first, so
 * the picture funnels into the target box. Row 0 is the edge closest to the target (the top).
 */
object GenieMath {
    const val COLS = 10
    const val ROWS = 24

    fun mesh(t: Float, from: GenieBox, to: GenieBox, cols: Int = COLS, rows: Int = ROWS): FloatArray {
        val out = FloatArray((cols + 1) * (rows + 1) * 2)
        var i = 0
        for (r in 0..rows) {
            val v = r / rows.toFloat()
            val tv = ((t - 0.38f * v) / 0.62f).coerceIn(0f, 1f)
            val pw = ease((tv * 1.35f).coerceIn(0f, 1f))
            val py = ease(tv)
            val cx = lerp(from.left + from.width / 2, to.left + to.width / 2, pw)
            val w = lerp(from.width, to.width, pw)
            val y = lerp(from.top + v * from.height, to.top + v * to.height, py)
            for (c in 0..cols) {
                val u = c / cols.toFloat()
                out[i++] = cx + (u - 0.5f) * w
                out[i++] = y
            }
        }
        return out
    }

    fun ease(t: Float): Float = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
}
```

`GenieOverlay.kt`:

```kotlin
package com.luma.core.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/** Drives the capture "genie" into the gallery icon and the icon's bounce afterwards. */
@Stable
class GenieState {
    internal var bitmap by mutableStateOf<Bitmap?>(null)
    internal var from by mutableStateOf<GenieBox?>(null)

    /** Bounds (root coordinates, px) of the view the picture flies into. */
    var target by mutableStateOf<GenieBox?>(null)

    internal val progress = Animatable(0f)
    private val bounceScale = Animatable(1f)

    /** Scale to apply to the target view; > 1 briefly after a genie lands. */
    val targetScale: Float get() = bounceScale.value

    /** Plays the genie from [from] into [target]; a newer call replaces a running one. */
    suspend fun play(image: Bitmap, from: GenieBox) {
        if (target == null) return bounce()
        bitmap = image
        this.from = from
        progress.snapTo(0f)
        progress.animateTo(1f, tween(620, easing = LinearEasing))
        bitmap = null
        bounce()
    }

    /** Icon pop without the flight (used when no preview frame is available). */
    suspend fun bounce() {
        bounceScale.snapTo(1f)
        bounceScale.animateTo(1.22f, tween(130))
        bounceScale.animateTo(1f, spring(dampingRatio = 0.4f))
    }
}

@Composable
fun rememberGenieState(): GenieState = remember { GenieState() }

@Composable
fun GenieOverlay(state: GenieState, modifier: Modifier = Modifier) {
    val bmp = state.bitmap ?: return
    val from = state.from ?: return
    val to = state.target ?: return
    val t = state.progress.value
    Canvas(modifier.fillMaxSize()) {
        val verts = GenieMath.mesh(t, from, to)
        drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bmp, GenieMath.COLS, GenieMath.ROWS, verts, 0, null, 0, null) }
    }
}
```

- [ ] **Step 7: Animated GIF and video thumbnails for every `AsyncImage`**

`LumaImageLoader.kt`:

```kotlin
package com.luma.core.designsystem

import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder

/** App-wide Coil loader: animated GIFs (gallery loops) and video poster frames. */
fun lumaImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
        add(VideoFrameDecoder.Factory())
    }
    .crossfade(true)
    .build()
```

`app/build.gradle.kts`: add `implementation(libs.coil.compose)`.
`LumaApplication`: `class LumaApplication : Application(), LumaGraph, SingletonImageLoader.Factory` with

```kotlin
    override fun newImageLoader(context: PlatformContext): ImageLoader = lumaImageLoader(context)
```

(imports `coil3.ImageLoader`, `coil3.PlatformContext`, `coil3.SingletonImageLoader`, `com.luma.core.designsystem.lumaImageLoader`).

- [ ] **Step 8: Run tests and build**

Run: `.\gradlew.bat :core:designsystem:testDebugUnitTest installDebug --console=plain`
Expected: `BUILD SUCCESSFUL`, GenieMathTest 3 tests passing, app installed.

- [ ] **Step 9: Commit**

```powershell
git add core/designsystem app
git commit -m "feat(designsystem): sticker art, playful badges, genie mesh and animated image loader" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 6: Shared dial in core:ui and the genie camera page

**Files:**
- Move: `feature/camera/.../ArcCameraSelector.kt` → `core/ui/src/main/kotlin/com/luma/core/ui/camera/ArcCameraSelector.kt`; `feature/camera/.../CameraCover.kt` → `core/ui/.../camera/CameraCover.kt`
- Create: `core/ui/.../AlbumText.kt`, `core/ui/.../TimeText.kt`
- Modify: `core/ui/build.gradle.kts`, `core/ui/src/main/res/values*/strings.xml`
- Modify: `feature/camera/.../CameraScreen.kt`, `CameraOverlays.kt`, `CameraViewModel.kt`; `app/.../LumaNavHost.kt`

**Interfaces:**
- Consumes: Task 5 `Sticker`, `StickerImage`, `NewBadge`, `BusyBadge`, `GenieState`, `GenieBox`, `GenieOverlay`; Task 4 `CaptureResult`.
- Produces:
  - `com.luma.core.ui.camera.ArcCameraSelector(cameras, selectedIndex, recording, onSelect, onFocusChange, onShutterTap, onShutterDoubleTap, onShutterLongPress, modifier, showAddSlot: Boolean = false)` — index `cameras.size` is the "+" slot when `showAddSlot`; `com.luma.core.ui.camera.ArcCenterY`
  - `@Composable fun Album.localizedName(): String`, `fun Album.sticker(): Sticker?`, `fun cameraSticker(cameraKey: String?): Sticker?`
  - `@Composable fun timeAgoLabel(thenMs: Long): String`
  - strings in `core:ui`: `camera_add_name`, `camera_add_desc`, `album_all`, `album_new`, `album_stickers`, `album_grids`, `album_loops`, `album_toon`, `album_anime`, `album_y2k`, `album_cyber`, `album_film`, `album_pixel`, `time_now`, `time_minutes`, `time_hours`, `time_yesterday`, `action_cancel`
  - `CameraScreen(graph, onOpenGallery, onOpenAppInfo, onCreateCamera)`

- [ ] **Step 1: Move the dial and cover**

```powershell
New-Item -ItemType Directory -Force core\ui\src\main\kotlin\com\luma\core\ui\camera | Out-Null
git mv feature/camera/src/main/kotlin/com/luma/feature/camera/ArcCameraSelector.kt core/ui/src/main/kotlin/com/luma/core/ui/camera/ArcCameraSelector.kt
git mv feature/camera/src/main/kotlin/com/luma/feature/camera/CameraCover.kt core/ui/src/main/kotlin/com/luma/core/ui/camera/CameraCover.kt
```

In both files change `package com.luma.feature.camera` → `package com.luma.core.ui.camera`. In `ArcCameraSelector.kt` replace `import com.luma.core.ui.localizedName` with:

```kotlin
import androidx.compose.ui.res.stringResource
import com.luma.core.ui.R
import com.luma.core.ui.localizedName
```

`core/ui/build.gradle.kts` dependencies become:

```kotlin
dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    implementation(project(":core:designsystem"))
}
```

- [ ] **Step 2: Add the "+" slot to the dial**

In `ArcCameraSelector`:
1. Add the parameter `showAddSlot: Boolean = false,` after `modifier`.
2. Directly after the `rememberUpdatedState` lines add `val slotCount = cameras.size + if (showAddSlot) 1 else 0`.
3. `modifier.pointerInput(cameras.size)` → `modifier.pointerInput(slotCount)`; `val maxOffset = cameras.size - MAX_OFFSET_MARGIN` → `val maxOffset = slotCount - MAX_OFFSET_MARGIN`; in `hitIndex` `for (i in cameras.indices)` → `for (i in 0 until slotCount)`; in the drag branch `coerceIn(0, cameras.lastIndex)` → `coerceIn(0, slotCount - 1)` and `coerceIn(0, (cameras.size - 1).coerceAtLeast(0))` → `coerceIn(0, (slotCount - 1).coerceAtLeast(0))`.
4. Replace the render loop with:

```kotlin
        for (i in 0 until slotCount) {
            val d = i - pos
            if (abs(d) > 4.5f) continue
            val cam = cameras.getOrNull(i)
            key(cam?.id ?: Long.MIN_VALUE) {
                ArcItem(
                    camera = cam,
                    d = d,
                    radiusPx = radiusPx,
                    recording = recording,
                    modifier = Modifier.offset(originX, ArcCenterY - LumaDims.ArcActiveOuter / 2),
                )
            }
        }
```

5. `ArcItem(camera: CameraProfile, …)` → `ArcItem(camera: CameraProfile?, …)`; its label line becomes `val label = camera?.localizedName() ?: stringResource(R.string.camera_add_name)`; the cover call `CameraCover(camera, Modifier.size(outer).alpha(1f - t))` becomes:

```kotlin
            if (camera != null) CameraCover(camera, Modifier.size(outer).alpha(1f - t)) else AddCover(Modifier.size(outer))
```

and `if (t > 0.01f) ShutterFace(...)` becomes `if (camera != null && t > 0.01f) ShutterFace(...)`.

Append to `CameraCover.kt`:

```kotlin
/** Dial slot that opens the custom-camera flow. */
@Composable
internal fun AddCover(modifier: Modifier = Modifier) {
    Box(
        modifier.background(Brush.linearGradient(listOf(Color(0xFFFFE3F4), Color(0xFFE9DDFF)))),
        contentAlignment = Alignment.Center,
    ) {
        StickerImage(Sticker.AlbumNew, Modifier.fillMaxSize(0.72f))
    }
}
```

(imports `androidx.compose.ui.Alignment`, `androidx.compose.foundation.layout.fillMaxSize`, `com.luma.core.designsystem.Sticker`, `com.luma.core.designsystem.StickerImage`).

- [ ] **Step 3: Album, camera-sticker and time helpers**

`core/ui/.../AlbumText.kt`:

```kotlin
package com.luma.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.Sticker
import com.luma.core.model.album.Album
import com.luma.core.model.album.OfficialAlbumKey
import com.luma.core.model.camera.BuiltInCameraKey

@Composable
fun Album.localizedName(): String = name ?: stringResource(
    when (key) {
        OfficialAlbumKey.STICKERS -> R.string.album_stickers
        OfficialAlbumKey.GRIDS -> R.string.album_grids
        OfficialAlbumKey.LOOPS -> R.string.album_loops
        OfficialAlbumKey.TOON -> R.string.album_toon
        OfficialAlbumKey.ANIME -> R.string.album_anime
        OfficialAlbumKey.Y2K -> R.string.album_y2k
        OfficialAlbumKey.CYBER -> R.string.album_cyber
        OfficialAlbumKey.FILM -> R.string.album_film
        OfficialAlbumKey.PIXEL -> R.string.album_pixel
        else -> R.string.album_all
    },
)

/** Sticker for official albums; user albums draw their initial instead (null). */
fun Album.sticker(): Sticker? = when (key) {
    OfficialAlbumKey.STICKERS -> Sticker.AlbumStickers
    OfficialAlbumKey.GRIDS -> Sticker.AlbumGrids
    OfficialAlbumKey.LOOPS -> Sticker.AlbumLoops
    OfficialAlbumKey.TOON -> Sticker.AlbumToon
    OfficialAlbumKey.ANIME -> Sticker.AlbumAnime
    OfficialAlbumKey.Y2K -> Sticker.AlbumY2k
    OfficialAlbumKey.CYBER -> Sticker.AlbumCyber
    OfficialAlbumKey.FILM -> Sticker.AlbumFilm
    OfficialAlbumKey.PIXEL -> Sticker.AlbumPixel
    else -> null
}

/** Small badge showing which camera made an item; null for the native camera / unknown. */
fun cameraSticker(cameraKey: String?): Sticker? = when (cameraKey) {
    BuiltInCameraKey.CUTOUT -> Sticker.AlbumStickers
    BuiltInCameraKey.NINE_GRID -> Sticker.AlbumGrids
    BuiltInCameraKey.GIF -> Sticker.AlbumLoops
    else -> null
}
```

`core/ui/.../TimeText.kt`:

```kotlin
package com.luma.core.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.luma.core.common.TimeAgo
import com.luma.core.common.timeAgo
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle

/** Short relative time like "now", "2h", "Mon" or "Nov 2" in the active language. */
@Composable
fun timeAgoLabel(thenMs: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (val t = timeAgo(System.currentTimeMillis(), thenMs)) {
        TimeAgo.JustNow -> stringResource(R.string.time_now)
        is TimeAgo.Minutes -> stringResource(R.string.time_minutes, t.count)
        is TimeAgo.Hours -> stringResource(R.string.time_hours, t.count)
        TimeAgo.Yesterday -> stringResource(R.string.time_yesterday)
        is TimeAgo.Weekday -> t.day.getDisplayName(JavaTextStyle.SHORT, locale)
        is TimeAgo.Date -> DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale).format(t.date)
    }
}
```

Append to `core/ui/src/main/res/values/strings.xml`:

```xml
    <string name="camera_add_name">New camera</string>
    <string name="camera_add_desc">Make your own look</string>
    <string name="album_all">All</string>
    <string name="album_new">New</string>
    <string name="album_stickers">Stickers</string>
    <string name="album_grids">Grids</string>
    <string name="album_loops">Loops</string>
    <string name="album_toon">Toon</string>
    <string name="album_anime">Anime</string>
    <string name="album_y2k">Y2K</string>
    <string name="album_cyber">Cyber</string>
    <string name="album_film">Film</string>
    <string name="album_pixel">Pixel</string>
    <string name="time_now">now</string>
    <string name="time_minutes">%1$dm</string>
    <string name="time_hours">%1$dh</string>
    <string name="time_yesterday">yday</string>
    <string name="action_cancel">Cancel</string>
```

Append to `core/ui/src/main/res/values-zh/strings.xml`:

```xml
    <string name="camera_add_name">新相机</string>
    <string name="camera_add_desc">做一台你的专属相机</string>
    <string name="album_all">全部</string>
    <string name="album_new">新建</string>
    <string name="album_stickers">贴纸</string>
    <string name="album_grids">九宫格</string>
    <string name="album_loops">动图</string>
    <string name="album_toon">卡通</string>
    <string name="album_anime">动漫</string>
    <string name="album_y2k">Y2K</string>
    <string name="album_cyber">赛博</string>
    <string name="album_film">胶片</string>
    <string name="album_pixel">像素</string>
    <string name="time_now">刚刚</string>
    <string name="time_minutes">%1$d分钟前</string>
    <string name="time_hours">%1$d小时前</string>
    <string name="time_yesterday">昨天</string>
    <string name="action_cancel">取消</string>
```

- [ ] **Step 4: Camera page — "+" slot, genie, playful badge**

`CameraViewModel.select` becomes `_selected.value = index.coerceIn(0, cameras.value.size)` (the last index is the "+" slot).

`CameraOverlays.kt`: delete `GalleryBadge` and its now-unused imports.

`CameraScreen.kt`:
1. Signature: `fun CameraScreen(graph: LumaGraph, onOpenGallery: () -> Unit, onOpenAppInfo: () -> Unit, onCreateCamera: () -> Unit)`; update the KDoc to “[onCreateCamera] opens the custom-camera flow from the dial's last slot.”
2. Imports: add `com.luma.core.ui.camera.ArcCameraSelector`, `com.luma.core.ui.camera.ArcCenterY`, `com.luma.core.designsystem.BusyBadge`, `com.luma.core.designsystem.NewBadge`, `com.luma.core.designsystem.GenieBox`, `com.luma.core.designsystem.GenieOverlay`, `com.luma.core.designsystem.rememberGenieState`, `com.luma.core.model.photoset.CaptureResult`, `androidx.compose.ui.layout.boundsInRoot`, `androidx.compose.ui.layout.onGloballyPositioned`, `androidx.compose.ui.layout.onSizeChanged`, `androidx.compose.ui.unit.IntSize`, `com.luma.core.ui.R as UiR`; remove `androidx.compose.ui.draw.scale`, `androidx.compose.ui.unit.IntOffset`.
3. State: replace `val fly = remember { Animatable(0f) }` with

```kotlin
    val genie = rememberGenieState()
    var screenSize by remember { mutableStateOf(IntSize.Zero) }
    val onAddSlot = cameras.isNotEmpty() && selected >= cameras.size
```

4. Add a helper below `mainExecutor`:

```kotlin
    /** Fly the current preview frame into the gallery icon (or just pop the icon). */
    fun playGenie() {
        val shot = previewView?.bitmap
        scope.launch {
            if (shot != null) genie.play(shot, GenieBox(0f, 0f, screenSize.width.toFloat(), screenSize.height.toFloat()))
            else genie.bounce()
        }
    }
```

5. Replace the `pendingWork` effect body's `when` with `if (vm.awaitFinished(id) == WorkStatus.FAILED) toast.show(ctx.getString(R.string.camera_generate_failed, name))`, and `onCaptured` with:

```kotlin
    fun onCaptured(result: CaptureResult?, cam: CameraProfile) {
        when {
            result == null -> toast.show(ctx.getString(R.string.camera_save_failed))
            result.workId != null -> pendingWork = result.workId to cam.localizedName(ctx)
        }
    }
```

6. In `takePhoto()` call `playGenie()` immediately before `controller.takePicture(`.
7. In `startRecording` finalize: success branches call `playGenie()` first; the normal video branch becomes `else -> { playGenie(); vm.onVideo(temp) { r -> if (r == null) toast.show(ctx.getString(R.string.camera_save_failed)) } }` and the GIF branch `gifClip -> { playGenie(); vm.onGifClip(temp, cam, frames.toList(), GIF_FRAME_MS.toInt()) { r -> onCaptured(r, cam) } }`.
8. `onShutterTap()` becomes:

```kotlin
    fun onShutterTap() {
        when {
            recording != null -> recording?.stop()
            onAddSlot -> onCreateCamera()
            camera?.kind == CameraKind.GIF -> startRecording(gifClip = true)
            else -> takePhoto()
        }
    }
```

9. `BoxWithConstraints(Modifier.fillMaxSize())` → `BoxWithConstraints(Modifier.fillMaxSize().onSizeChanged { screenSize = it })`.
10. Gallery icon block becomes:

```kotlin
                Box(
                    Modifier
                        .graphicsLayer {
                            rotationZ = upright
                            scaleX = genie.targetScale
                            scaleY = genie.targetScale
                        }
                        .onGloballyPositioned { c -> c.boundsInRoot().let { b -> genie.target = GenieBox(b.left, b.top, b.width, b.height) } },
                ) {
                    LumaIconButton(LumaIcon.Photo, stringResource(R.string.camera_gallery), onOpenGallery)
                    when {
                        badge.processing > 0 -> BusyBadge(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp), badgeSize = 18.dp)
                        badge.unseen > 0 -> NewBadge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-8).dp), badgeSize = 26.dp)
                    }
                }
```

11. Label: replace `cameras.getOrNull(if (dragging) focusIndex else selected)?.let { cam -> CameraLabel(name = cam.localizedName(), description = cam.localizedDescription(), …) }` with

```kotlin
            val labelCamera = cameras.getOrNull(if (dragging) focusIndex else selected)
            if (cameras.isNotEmpty()) {
                CameraLabel(
                    name = labelCamera?.localizedName() ?: stringResource(UiR.string.camera_add_name),
                    description = if (labelCamera != null) labelCamera.localizedDescription() else stringResource(UiR.string.camera_add_desc),
                    rotation = upright,
                    modifier = Modifier
                        .align(if (landscape) Alignment.Center else Alignment.TopCenter)
                        .then(if (landscape) Modifier else Modifier.statusBarsPadding().padding(top = CamLabelTop))
                        .alpha(labelAlpha),
                )
            }
```

12. `ArcCameraSelector(...)` call gets `showAddSlot = true`.
13. Replace the whole `if (fly.value > 0f) { … }` block with `GenieOverlay(genie)`.

`LumaNavHost` camera destination:

```kotlin
        composable(Routes.CAMERA) {
            CameraScreen(
                graph = app,
                onOpenGallery = { nav.navigate(Routes.GALLERY) },
                onOpenAppInfo = { nav.navigate(Routes.APP_INFO) },
                onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
            )
        }
```

- [ ] **Step 5: Build and verify on device**

Run: `.\gradlew.bat installDebug --console=plain` → `BUILD SUCCESSFUL`.
On the device: take a native photo → the frame funnels into the top-left icon (≈0.6 s), the icon pops; take a cutout photo → spinning rainbow badge until done, then the winking mascot; swipe the dial to the end → “New camera / Make your own look” with the “+” sticker; tap the shutter there → custom-camera screen opens; double-tap still flips the lens; take two photos back-to-back → no crash. `adb logcat -d -s AndroidRuntime:E` is empty.

- [ ] **Step 6: Commit**

```powershell
git add -A core/ui feature/camera app
git commit -m "feat(camera): shared dial with add slot, genie capture and sticker badges" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 7: Gallery home — albums row and stacked set cards

**Files:**
- Create: `feature/gallery/.../GalleryViewModel.kt`, `home/AlbumRow.kt`, `home/PhotoSetCard.kt`, `home/SetActionsSheet.kt`, `home/AlbumNameDialog.kt`
- Modify: `feature/gallery/.../GalleryScreen.kt`, `feature/gallery/src/main/res/values*/strings.xml`, `app/.../LumaNavHost.kt`

**Interfaces:**
- Consumes: `graph.photoSets.observeSummaries`, `graph.albums.*`, `graph.photoSets.deleteSet`, `graph.media.importFromPicker`; `Album.localizedName()`, `Album.sticker()`, `cameraSticker()`, `timeAgoLabel()`; `NewBadge`, `BusyBadge`, `StickerImage`.
- Produces: `GalleryScreen(graph: LumaGraph, onBack: () -> Unit, onOpenSet: (Long) -> Unit)` (Task 8 wires `onOpenSet`).

- [ ] **Step 1: Strings**

`feature/gallery/src/main/res/values/strings.xml` — add above the create-camera keys:

```xml
    <string name="gallery_import">Import</string>
    <string name="gallery_empty">Nothing here yet. Go shoot something!</string>
    <string name="gallery_import_done">Imported</string>
    <string name="gallery_import_failed">Import failed: %1$s</string>
    <string name="set_add_to_album">Add to album</string>
    <string name="set_new_album">New album</string>
    <string name="set_remove_from_album">Remove from this album</string>
    <string name="set_delete">Delete set</string>
    <string name="set_delete_title">Delete this set?</string>
    <string name="set_delete_body">The original and everything made from it will be gone.</string>
    <string name="set_added_to_album">Added to %1$s</string>
    <string name="album_create_title">New album</string>
    <string name="album_rename_title">Rename album</string>
    <string name="album_name_hint">Album name</string>
    <string name="album_save">Save</string>
    <string name="album_delete">Delete album</string>
```

`values-zh/strings.xml`:

```xml
    <string name="gallery_import">导入</string>
    <string name="gallery_empty">这里还空空的，去拍点什么吧！</string>
    <string name="gallery_import_done">已导入</string>
    <string name="gallery_import_failed">导入失败：%1$s</string>
    <string name="set_add_to_album">加入相册</string>
    <string name="set_new_album">新建相册</string>
    <string name="set_remove_from_album">从当前相册移除</string>
    <string name="set_delete">删除整组</string>
    <string name="set_delete_title">删除这一组？</string>
    <string name="set_delete_body">原图和由它生成的所有照片都会被删除。</string>
    <string name="set_added_to_album">已加入「%1$s」</string>
    <string name="album_create_title">新建相册</string>
    <string name="album_rename_title">重命名相册</string>
    <string name="album_name_hint">相册名称</string>
    <string name="album_save">保存</string>
    <string name="album_delete">删除相册</string>
```

- [ ] **Step 2: View model**

`GalleryViewModel.kt`:

```kotlin
package com.luma.feature.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.album.Album
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val graph: LumaGraph) : ViewModel() {
    val albums: StateFlow<List<Album>> =
        graph.albums.observeAlbums().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _albumId = MutableStateFlow<Long?>(null)
    val albumId: StateFlow<Long?> = _albumId.asStateFlow()

    /** Null until the first load so the screen does not flash the empty state. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val sets: StateFlow<List<PhotoSetSummary>?> = _albumId
        .flatMapLatest { graph.photoSets.observeSummaries(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectAlbum(id: Long?) { _albumId.value = id }

    fun import(uri: Uri, onResult: (LumaResult<*>) -> Unit) {
        viewModelScope.launch { onResult(graph.media.importFromPicker(uri)) }
    }

    fun createAlbum(name: String, addSetId: Long?, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch {
            val r = graph.albums.create(name)
            if (r is LumaResult.Ok && addSetId != null) graph.albums.addSet(r.value, addSetId)
            onResult(r)
        }
    }

    fun renameAlbum(id: Long, name: String, onResult: (LumaResult<Unit>) -> Unit) {
        viewModelScope.launch { onResult(graph.albums.rename(id, name)) }
    }

    fun deleteAlbum(id: Long) {
        if (_albumId.value == id) _albumId.value = null
        viewModelScope.launch { graph.albums.delete(id) }
    }

    fun addToAlbum(albumId: Long, setId: Long) { viewModelScope.launch { graph.albums.addSet(albumId, setId) } }
    fun removeFromAlbum(albumId: Long, setId: Long) { viewModelScope.launch { graph.albums.removeSet(albumId, setId) } }
    fun deleteSet(setId: Long) { viewModelScope.launch { graph.photoSets.deleteSet(setId) } }

    class Factory(private val graph: LumaGraph) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(graph) as T
    }
}
```

- [ ] **Step 3: Album row**

`home/AlbumRow.kt`:

```kotlin
package com.luma.feature.gallery.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.Album
import com.luma.core.ui.localizedName
import com.luma.core.ui.sticker
import com.luma.core.ui.R as UiR

/** All · non-empty official albums · user albums · "+". Long-press a user album to rename/delete it. */
@Composable
internal fun AlbumRow(
    albums: List<Album>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    onCreate: () -> Unit,
    onEdit: (Album) -> Unit,
) {
    val visible = albums.filter { !it.isOfficial || it.setCount > 0 || it.id == selectedId }
    LazyRow(contentPadding = PaddingValues(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all") { AlbumChip(Sticker.AlbumAll, stringResource(UiR.string.album_all), selectedId == null, onClick = { onSelect(null) }) }
        items(visible, key = { it.id }) { a ->
            AlbumChip(a.sticker(), a.localizedName(), a.id == selectedId, onClick = { onSelect(a.id) }, onLongClick = if (a.isOfficial) null else ({ onEdit(a) }))
        }
        item(key = "new") { AlbumChip(Sticker.AlbumNew, stringResource(UiR.string.album_new), false, onClick = onCreate) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumChip(sticker: Sticker?, label: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val scale by animateFloatAsState(if (selected) 1.1f else 1f, label = "albumChip")
    Column(
        Modifier.width(64.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(58.dp, 52.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = if (selected) -6f else 0f
            },
            contentAlignment = Alignment.Center,
        ) {
            if (sticker != null) StickerImage(sticker, Modifier.fillMaxSize()) else Initial(label)
        }
        Text(
            label,
            style = LumaType.Tiny.copy(fontWeight = FontWeight.ExtraBold),
            color = if (selected) Color.White else Color(0xFF3B2A66),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = (if (selected) Modifier.background(LumaColors.InkLight, LumaShapes.Pill) else Modifier).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun Initial(label: String) {
    Box(
        Modifier.size(46.dp).background(Brush.linearGradient(LumaColors.PopGradient), CircleShape).border(3.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
    }
}
```

- [ ] **Step 4: Stacked set card**

`home/PhotoSetCard.kt`:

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
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.BusyBadge
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.NewBadge
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.ui.cameraSticker
import com.luma.core.ui.timeAgoLabel
import java.io.File

private val TileShape = RoundedCornerShape(18.dp)
private val Step = 11.dp
private val TileHeight = 150.dp

/**
 * One photo set as a pile of up to three photos: newest in front (bottom-left), older ones
 * peeking toward the top-right. The whole pile sways a little.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoSetCard(
    summary: PhotoSetSummary,
    cameras: List<CameraProfile>,
    resolve: (String) -> File,
    swayPhase: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val sway by rememberInfiniteTransition(label = "sway").animateFloat(
        -1.2f, 1.2f,
        infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(swayPhase % 4 * 500)),
        label = "swayAngle",
    )
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(TileHeight + Step * 2 + 24.dp)
            .graphicsLayer { rotationZ = sway }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        val tileWidth = maxWidth - Step * 2
        summary.previews.indices.reversed().forEach { depth ->
            val asset = summary.previews[depth]
            Box(
                Modifier
                    .offset(x = Step * depth, y = Step * (2 - depth))
                    .size(tileWidth, TileHeight)
                    .shadow(8.dp, TileShape, spotColor = LumaColors.PopViolet.copy(alpha = 0.3f))
                    .clip(TileShape)
                    .background(Color.White)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                LocalMedia(resolve(asset.thumbnailPath ?: asset.storagePath), Modifier.fillMaxSize())
                if (depth == 0) {
                    val key = (summary.latest as? PhotoSetItem.Creation)?.work?.work?.cameraProfileId
                        ?.let { id -> cameras.firstOrNull { it.id == id }?.key }
                    cameraSticker(key)?.let { StickerImage(it, Modifier.align(Alignment.BottomStart).padding(4.dp).size(32.dp, 28.dp)) }
                }
            }
        }
        when {
            summary.processing -> BusyBadge(Modifier.align(Alignment.TopEnd).offset(4.dp, 4.dp), badgeSize = 28.dp)
            summary.unseen -> NewBadge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-2).dp), badgeSize = 40.dp)
        }
        if (summary.itemCount > 1) {
            Text(
                "${summary.itemCount}",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 30.dp)
                    .border(2.dp, Color.White, LumaShapes.Pill)
                    .background(Brush.horizontalGradient(listOf(LumaColors.PopMagenta, LumaColors.PopOrange)), LumaShapes.Pill)
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Text(
            timeAgoLabel(summary.set.lastActivityAt),
            color = Color(0xFF7A6CA6),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp),
        )
    }
}
```

- [ ] **Step 5: Long-press sheet and album dialog**

`home/SetActionsSheet.kt`:

```kotlin
package com.luma.feature.gallery.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaType
import com.luma.core.model.album.Album
import com.luma.core.ui.localizedName
import com.luma.feature.gallery.R
import com.luma.core.ui.R as UiR

/** Long-press menu of a set card: file it into a user album, take it out of the current one, delete it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetActionsSheet(
    userAlbums: List<Album>,
    currentAlbum: Album?,
    onAddTo: (Album) -> Unit,
    onNewAlbum: () -> Unit,
    onRemoveFromCurrent: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.set_add_to_album), style = LumaType.Section, color = LumaColors.InkLight, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            userAlbums.filter { it.id != currentAlbum?.id }.forEach { a -> Row(a.localizedName()) { onAddTo(a) } }
            Row("＋ " + stringResource(R.string.set_new_album), onClick = onNewAlbum)
            if (currentAlbum != null) Row(stringResource(R.string.set_remove_from_album), onClick = onRemoveFromCurrent)
            Row(stringResource(R.string.set_delete), color = LumaColors.ErrorCoral, onClick = onDelete)
        }
    }
}

@Composable
private fun Row(label: String, color: Color = LumaColors.InkLight, onClick: () -> Unit) {
    Text(label, style = LumaType.Button, color = color, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp))
}

@Composable
internal fun DeleteSetDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_delete_title)) },
        text = { Text(stringResource(R.string.set_delete_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(UiR.string.action_delete), color = LumaColors.ErrorCoral) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) } },
    )
}
```

`home/AlbumNameDialog.kt`:

```kotlin
package com.luma.feature.gallery.home

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.LumaColors
import com.luma.core.model.Limits
import com.luma.feature.gallery.R
import com.luma.core.ui.R as UiR

/** Create or rename a user album; [onDelete] adds a delete action when editing. */
@Composable
internal fun AlbumNameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= Limits.ALBUM_NAME_MAX) name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.album_name_hint)) },
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text(stringResource(R.string.album_save)) } },
        dismissButton = {
            if (onDelete != null) {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.album_delete), color = LumaColors.ErrorCoral) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.action_cancel)) }
            }
        },
    )
}
```

- [ ] **Step 6: Gallery screen**

Replace `GalleryScreen.kt`:

```kotlin
package com.luma.feature.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.Sticker
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.album.Album
import com.luma.core.model.photoset.PhotoSetSummary
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.home.AlbumNameDialog
import com.luma.feature.gallery.home.AlbumRow
import com.luma.feature.gallery.home.DeleteSetDialog
import com.luma.feature.gallery.home.PhotoSetCard
import com.luma.feature.gallery.home.SetActionsSheet
import com.luma.core.ui.R as UiR

private sealed interface AlbumNameRequest {
    data class Create(val addSetId: Long?) : AlbumNameRequest
    data class Rename(val album: Album) : AlbumNameRequest
}

/** Photo sets as stacked cards, filtered by the album row. Tap a card to open the set. */
@Composable
fun GalleryScreen(graph: LumaGraph, onBack: () -> Unit, onOpenSet: (Long) -> Unit) {
    val vm: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory(graph))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val albums by vm.albums.collectAsState()
    val albumId by vm.albumId.collectAsState()
    val sets by vm.sets.collectAsState()
    val cameras by vm.cameras.collectAsState()
    var menuFor by remember { mutableStateOf<PhotoSetSummary?>(null) }
    var confirmDelete by remember { mutableStateOf<Long?>(null) }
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
        Modifier.fillMaxSize().background(LumaColors.GalleryPaper).drawBehind {
            drawRect(
                Brush.radialGradient(
                    LumaColors.PopGradient.map { it.copy(alpha = 0.35f) } + LumaColors.GalleryPaper.copy(alpha = 0f),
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
                    LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack, background = LumaColors.SurfaceLight, tint = LumaColors.InkLight)
                    Text(
                        stringResource(R.string.gallery_title),
                        style = TextStyle(brush = Brush.linearGradient(listOf(LumaColors.PopViolet, LumaColors.PopMagenta, LumaColors.PopOrange)), fontSize = 28.sp, fontWeight = FontWeight.Black),
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                    LumaIconButton(
                        LumaIcon.Add, stringResource(R.string.gallery_import),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        background = LumaColors.SurfaceLight, tint = LumaColors.InkLight,
                    )
                }
            }
            item(span = { GridItemSpan(2) }) {
                AlbumRow(
                    albums = albums,
                    selectedId = albumId,
                    onSelect = vm::selectAlbum,
                    onCreate = { nameRequest = AlbumNameRequest.Create(addSetId = null) },
                    onEdit = { nameRequest = AlbumNameRequest.Rename(it) },
                )
            }
            val list = sets
            if (list != null && list.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        StickerImage(Sticker.BadgeNew, Modifier.size(140.dp))
                        Text(stringResource(R.string.gallery_empty), style = LumaType.Body, color = LumaColors.MuteLight, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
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
                        onLongClick = { menuFor = s },
                    )
                }
            }
        }
    }

    menuFor?.let { s ->
        val current = albums.firstOrNull { it.id == albumId }
        SetActionsSheet(
            userAlbums = albums.filter { !it.isOfficial },
            currentAlbum = current,
            onAddTo = { a ->
                vm.addToAlbum(a.id, s.set.id)
                menuFor = null
                toast.show(ctx.getString(R.string.set_added_to_album, a.name.orEmpty()))
            },
            onNewAlbum = {
                nameRequest = AlbumNameRequest.Create(addSetId = s.set.id)
                menuFor = null
            },
            onRemoveFromCurrent = {
                current?.let { vm.removeFromAlbum(it.id, s.set.id) }
                menuFor = null
            },
            onDelete = {
                confirmDelete = s.set.id
                menuFor = null
            },
            onDismiss = { menuFor = null },
        )
    }

    confirmDelete?.let { id ->
        DeleteSetDialog(
            onConfirm = {
                vm.deleteSet(id)
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null },
        )
    }

    when (val req = nameRequest) {
        is AlbumNameRequest.Create -> AlbumNameDialog(
            title = stringResource(R.string.album_create_title),
            initial = "",
            onConfirm = { name ->
                vm.createAlbum(name, req.addSetId) { r ->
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
            initial = req.album.localizedName(),
            onConfirm = { name ->
                vm.renameAlbum(req.album.id, name) { r ->
                    when (r) {
                        is LumaResult.Ok -> nameRequest = null
                        is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                    }
                }
            },
            onDismiss = { nameRequest = null },
            onDelete = {
                vm.deleteAlbum(req.album.id)
                nameRequest = null
            },
        )
        null -> Unit
    }
}
```

`LumaNavHost` gallery destination: `GalleryScreen(graph = app, onBack = { nav.popBackStack() }, onOpenSet = { })` (Task 8 routes it).

- [ ] **Step 7: Build and verify on device**

Run: `.\gradlew.bat installDebug --console=plain` → `BUILD SUCCESSFUL`.
On the device (English and Chinese via ⋯ → language): the gallery shows the gradient title, the album row (All, Stickers/Grids/Loops only when they contain sets, “+ New”), two-column stacked cards leaning top-right that sway; the newest set is first; a processing set shows the rainbow spinner, an unseen one the winking mascot; long-press a card → add to a new album, the album chip appears with its initial; long-press the album chip → rename, then delete (sets stay); long-press a card → Delete set → confirm → it disappears; import a photo → a new card appears first.

- [ ] **Step 8: Commit**

```powershell
git add -A feature/gallery app
git commit -m "feat(gallery): stacked photo-set cards with official and user albums" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 8: Set detail — pager, swipe-up delete with undo, share menu, re-create dial

**Files:**
- Create: `feature/gallery/.../set/PhotoSetViewModel.kt`, `set/PhotoSetScreen.kt`, `set/ItemPage.kt`, `set/GridTileViewer.kt`, `set/ShareMenu.kt`, `set/PageDots.kt`
- Modify: `feature/gallery/src/main/res/values*/strings.xml`, `app/.../LumaNavHost.kt`

**Interfaces:**
- Consumes: `graph.photoSets.observeItems/deleteItem/markViewed`, `graph.works.recreate/retry/saveAllToGallery/shareIntent`, `PhotoSetItems.primaryAsset/exportAssets`, `RecreateRules.canRecreate`, `ArcCameraSelector(showAddSlot = true)`, `ArcCenterY`, `Checkerboard`, `BusyBadge`, `StickerImage`, `cameraSticker`, `storedErrorText`, `localizedName`, `localizedText`.
- Produces: `PhotoSetScreen(graph: LumaGraph, setId: Long, onBack: () -> Unit, onCreateCamera: () -> Unit)`; route `set/{id}`.

- [ ] **Step 1: Strings**

`values/strings.xml` add:

```xml
    <string name="set_share">Share</string>
    <string name="set_share_save">Save to photos</string>
    <string name="set_share_to">Share to…</string>
    <string name="set_saved">Saved to your photos</string>
    <string name="set_save_failed">Couldn\'t save: %1$s</string>
    <string name="set_deleted">Deleted</string>
    <string name="set_undo">Undo</string>
    <string name="set_recreating">Making your %1$s…</string>
    <string name="set_swipe_hint">Swipe up to delete</string>
    <string name="set_play">Play</string>
```

`values-zh/strings.xml` add:

```xml
    <string name="set_share">分享</string>
    <string name="set_share_save">保存到相册</string>
    <string name="set_share_to">分享到…</string>
    <string name="set_saved">已保存到相册</string>
    <string name="set_save_failed">保存失败：%1$s</string>
    <string name="set_deleted">已删除</string>
    <string name="set_undo">撤销</string>
    <string name="set_recreating">正在生成「%1$s」…</string>
    <string name="set_swipe_hint">上滑删除</string>
    <string name="set_play">播放</string>
```

- [ ] **Step 2: View model with deferred delete**

`set/PhotoSetViewModel.kt`:

```kotlin
package com.luma.feature.gallery.set

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val UNDO_MS = 5_000L

class PhotoSetViewModel(private val graph: LumaGraph, setId: Long) : ViewModel() {
    private val pendingDelete = MutableStateFlow<PhotoSetItem?>(null)
    private var deleteJob: Job? = null

    /** Deletes must survive the screen closing, so they run outside viewModelScope. */
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Null until loaded; an item awaiting deletion is already hidden. */
    val items: StateFlow<List<PhotoSetItem>?> =
        combine(graph.photoSets.observeItems(setId), pendingDelete) { items, pending -> items.filterNot { it.key == pending?.key } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cameras: StateFlow<List<CameraProfile>> =
        graph.cameras.observeEnabled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val undoVisible: StateFlow<Boolean> =
        pendingDelete.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Hides [item] now and deletes it after the undo window (or when the screen goes away). */
    fun delete(item: PhotoSetItem) {
        deleteJob?.cancel()
        commitPendingDelete()
        pendingDelete.value = item
        deleteJob = viewModelScope.launch {
            delay(UNDO_MS)
            commitPendingDelete()
        }
    }

    fun undoDelete() {
        deleteJob?.cancel()
        pendingDelete.value = null
    }

    private fun commitPendingDelete() {
        val item = pendingDelete.value ?: return
        pendingDelete.value = null
        cleanup.launch { graph.photoSets.deleteItem(item) }
    }

    override fun onCleared() {
        commitPendingDelete()
    }

    fun markViewed(item: PhotoSetItem) {
        viewModelScope.launch { graph.photoSets.markViewed(item) }
    }

    fun recreate(item: PhotoSetItem, camera: CameraProfile, onResult: (LumaResult<Long>) -> Unit) {
        viewModelScope.launch { onResult(graph.works.recreate(item, camera)) }
    }

    fun retry(workId: Long) {
        viewModelScope.launch { graph.works.retry(workId) }
    }

    fun save(item: PhotoSetItem, onResult: (LumaResult<Int>) -> Unit) {
        viewModelScope.launch { onResult(graph.works.saveAllToGallery(PhotoSetItems.exportAssets(item))) }
    }

    fun shareIntent(item: PhotoSetItem): Intent? =
        PhotoSetItems.exportAssets(item).takeIf { it.isNotEmpty() }?.let { graph.works.shareIntent(it) }

    /** Still image to show for [asset]: the poster frame for videos, the file itself otherwise. */
    fun file(asset: MediaAsset): File = graph.store.resolve(asset.thumbnailPath?.takeIf { asset.kind == MediaKind.VIDEO } ?: asset.storagePath)

    fun videoFile(asset: MediaAsset): File = graph.store.resolve(asset.storagePath)

    class Factory(private val graph: LumaGraph, private val setId: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PhotoSetViewModel(graph, setId) as T
    }
}
```

- [ ] **Step 3: Small pieces — dots, share menu, tile viewer**

`set/PageDots.kt`:

```kotlin
package com.luma.feature.gallery.set

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaShapes
import java.util.Locale

private const val MAX_DOTS = 10

/** Gradient pill for the current page; falls back to "3 / 24" for long sets. */
@Composable
internal fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    if (count <= 1) return
    if (count > MAX_DOTS) {
        Text(String.format(Locale.US, "%d / %d", current + 1, count), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = modifier)
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == current) 22.dp else 7.dp, label = "dot")
            Box(
                Modifier.width(width).height(7.dp).background(
                    if (i == current) Brush.horizontalGradient(listOf(LumaColors.PopMagenta, LumaColors.PopSunny))
                    else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.3f))),
                    LumaShapes.Pill,
                ),
            )
        }
    }
}
```

`set/ShareMenu.kt`:

```kotlin
package com.luma.feature.gallery.set

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.feature.gallery.R

/** Top-right share button: save to the system gallery or hand off to another app. */
@Composable
internal fun ShareMenu(onSave: () -> Unit, onShare: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        LumaIconButton(LumaIcon.Share, stringResource(R.string.set_share), { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.set_share_save)) }, onClick = { open = false; onSave() })
            DropdownMenuItem(text = { Text(stringResource(R.string.set_share_to)) }, onClick = { open = false; onShare() })
        }
    }
}
```

`set/GridTileViewer.kt`:

```kotlin
package com.luma.feature.gallery.set

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import java.io.File
import java.util.Locale
import com.luma.core.ui.R as UiR

/** Full-screen swipe through the tiles of a grid, starting at [start]. */
@Composable
internal fun GridTileViewer(tiles: List<File>, start: Int, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start, pageCount = { tiles.size })
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                LocalMedia(tiles[page], Modifier.fillMaxSize(), ContentScale.Fit)
            }
            LumaIconButton(LumaIcon.Close, stringResource(UiR.string.action_close), onClose, Modifier.statusBarsPadding().padding(16.dp))
            Text(
                String.format(Locale.US, "%d / %d", pager.currentPage + 1, tiles.size),
                color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 26.dp),
            )
        }
    }
}
```

- [ ] **Step 4: One page of the set**

`set/ItemPage.kt`:

```kotlin
package com.luma.feature.gallery.set

import android.widget.VideoView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.luma.core.designsystem.BusyBadge
import com.luma.core.designsystem.Checkerboard
import com.luma.core.designsystem.LocalMedia
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.designsystem.StickerImage
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.media.MediaAsset
import com.luma.core.model.media.MediaKind
import com.luma.core.model.photoset.PhotoSetItem
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkStatus
import com.luma.core.ui.cameraSticker
import com.luma.core.ui.storedErrorText
import com.luma.feature.gallery.R
import java.io.File
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import com.luma.core.ui.R as UiR

private val CardShape = RoundedCornerShape(24.dp)

/** Photo card that can be flung upward to delete; content depends on the item type and state. */
@Composable
internal fun ItemPage(
    item: PhotoSetItem,
    cameras: List<CameraProfile>,
    file: (MediaAsset) -> File,
    videoFile: (MediaAsset) -> File,
    onDelete: () -> Unit,
    onOpenTiles: (List<File>, Int) -> Unit,
    onRetry: (Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    LaunchedEffect(item.key) { offsetY.snapTo(0f) }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val travel = constraints.maxHeight.toFloat()
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .graphicsLayer {
                    translationY = offsetY.value
                    rotationZ = offsetY.value / travel * 8f
                    alpha = 1f - (-offsetY.value / travel).coerceIn(0f, 1f) * 0.7f
                }
                .pointerInput(item.key) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offsetY.value < -travel * 0.22f) {
                                    offsetY.animateTo(-travel * 1.2f, tween(220))
                                    onDelete()
                                } else {
                                    offsetY.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offsetY.animateTo(0f, spring()) } },
                    ) { change, dy ->
                        change.consume()
                        scope.launch { offsetY.snapTo((offsetY.value + dy).coerceAtMost(0f)) }
                    }
                }
                .shadow(24.dp, CardShape, spotColor = LumaColors.PopMagenta.copy(alpha = 0.5f))
                .clip(CardShape)
                .border(5.dp, Color.White, CardShape)
                .background(Color.Black),
        ) {
            ItemContent(item, file, videoFile, onOpenTiles, onRetry)
            val key = (item as? PhotoSetItem.Creation)?.work?.work?.cameraProfileId?.let { id -> cameras.firstOrNull { it.id == id }?.key }
            cameraSticker(key)?.let { StickerImage(it, Modifier.align(Alignment.BottomStart).padding(12.dp).size(48.dp, 43.dp)) }
        }
    }
}

@Composable
private fun ItemContent(
    item: PhotoSetItem,
    file: (MediaAsset) -> File,
    videoFile: (MediaAsset) -> File,
    onOpenTiles: (List<File>, Int) -> Unit,
    onRetry: (Long) -> Unit,
) {
    val primary = PhotoSetItems.primaryAsset(item)
    val work = (item as? PhotoSetItem.Creation)?.work
    when {
        work != null && (work.work.status == WorkStatus.PROCESSING || work.work.status == WorkStatus.DRAFT) -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            primary?.let { LocalMedia(file(it), Modifier.fillMaxSize().alpha(0.45f), ContentScale.Fit) }
            BusyBadge(badgeSize = 56.dp)
        }
        work != null && work.work.status == WorkStatus.FAILED -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            primary?.let { LocalMedia(file(it), Modifier.fillMaxSize().alpha(0.3f), ContentScale.Fit) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(storedErrorText(work.work.errorMessage), style = LumaType.Body, color = Color.White, textAlign = TextAlign.Center)
                Text(
                    stringResource(UiR.string.action_retry), style = LumaType.Button, color = Color.White,
                    modifier = Modifier.padding(top = 12.dp).background(LumaColors.PopMagenta, LumaShapes.Pill)
                        .clickable { onRetry(work.work.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        work != null && work.work.kind == WorkKind.IMAGE_SPLIT -> GridBoard(work.outputs.map(file), onOpenTiles)
        work != null && work.work.kind == WorkKind.AI_STILL -> Box(Modifier.fillMaxSize()) {
            Checkerboard(Modifier.fillMaxSize())
            primary?.let { LocalMedia(file(it), Modifier.fillMaxSize(), ContentScale.Fit) }
        }
        item is PhotoSetItem.Original && item.asset.kind == MediaKind.VIDEO -> VideoContent(item.asset, file, videoFile)
        else -> primary?.let { LocalMedia(file(it), Modifier.fillMaxSize(), ContentScale.Fit) }
    }
}

/** Grid result shown as the board you would post; tap a tile to look at it alone. */
@Composable
private fun GridBoard(tiles: List<File>, onOpenTiles: (List<File>, Int) -> Unit) {
    val cols = ceil(sqrt(tiles.size.toDouble())).toInt().coerceAtLeast(1)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().aspectRatio(1f).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            tiles.chunked(cols).forEachIndexed { r, row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEachIndexed { c, tile ->
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).clickable { onOpenTiles(tiles, r * cols + c) }) {
                            LocalMedia(tile, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoContent(asset: MediaAsset, file: (MediaAsset) -> File, videoFile: (MediaAsset) -> File) {
    var playing by remember(asset.id) { mutableStateOf(false) }
    if (playing) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoPath(videoFile(asset).absolutePath)
                    setOnCompletionListener { playing = false }
                    start()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(Modifier.fillMaxSize().clickable { playing = true }, contentAlignment = Alignment.Center) {
            LocalMedia(file(asset), Modifier.fillMaxSize(), ContentScale.Fit)
            Box(Modifier.size(64.dp).background(Color.Black.copy(alpha = 0.45f), LumaShapes.Circle), contentAlignment = Alignment.Center) {
                LumaIconGlyph(LumaIcon.Play, Color.White, size = 28.dp)
            }
        }
    }
}
```

- [ ] **Step 5: The set screen**

`set/PhotoSetScreen.kt`:

```kotlin
package com.luma.feature.gallery.set

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luma.core.common.LumaResult
import com.luma.core.data.di.LumaGraph
import com.luma.core.designsystem.LocalLumaToast
import com.luma.core.designsystem.LumaColors
import com.luma.core.designsystem.LumaIcon
import com.luma.core.designsystem.LumaIconButton
import com.luma.core.designsystem.LumaIconGlyph
import com.luma.core.designsystem.LumaShapes
import com.luma.core.designsystem.LumaType
import com.luma.core.model.camera.RecreateRules
import com.luma.core.model.photoset.PhotoSetItems
import com.luma.core.ui.camera.ArcCameraSelector
import com.luma.core.ui.camera.ArcCenterY
import com.luma.core.ui.localizedName
import com.luma.core.ui.localizedText
import com.luma.feature.gallery.R
import java.io.File
import com.luma.core.ui.R as UiR

private const val HINTS = "luma_hints"
private const val KEY_SWIPE_HINT = "set_swipe_up_seen"

/** One photo set: swipe between items, fling up to delete, re-create with the dial, share top-right. */
@Composable
fun PhotoSetScreen(graph: LumaGraph, setId: Long, onBack: () -> Unit, onCreateCamera: () -> Unit) {
    val vm: PhotoSetViewModel = viewModel(key = "set-$setId", factory = PhotoSetViewModel.Factory(graph, setId))
    val ctx = LocalContext.current
    val toast = LocalLumaToast.current
    val loaded by vm.items.collectAsState()
    val cameras by vm.cameras.collectAsState()
    val undoVisible by vm.undoVisible.collectAsState()
    val items = loaded.orEmpty()

    // The last item was deleted (and the undo window closed): the set is gone.
    LaunchedEffect(loaded, undoVisible) { if (loaded?.isEmpty() == true && !undoVisible) onBack() }

    val pager = rememberPagerState(pageCount = { items.size })
    val current = items.getOrNull(pager.currentPage.coerceAtMost((items.size - 1).coerceAtLeast(0)))
    var tiles by remember { mutableStateOf<Pair<List<File>, Int>?>(null) }
    var dialIndex by remember { mutableIntStateOf(0) }
    var jumpToFirst by remember { mutableStateOf(false) }

    LaunchedEffect(items.firstOrNull()?.key) {
        if (jumpToFirst && items.isNotEmpty()) {
            pager.animateScrollToPage(0)
            jumpToFirst = false
        }
    }
    LaunchedEffect(current?.key) { current?.let(vm::markViewed) }

    val source = current?.let { PhotoSetItems.primaryAsset(it) }
    val dialCameras = remember(cameras, source?.kind) {
        source?.let { s -> cameras.filter { RecreateRules.canRecreate(it, s.kind) } }.orEmpty()
    }
    LaunchedEffect(dialCameras.size) { dialIndex = dialIndex.coerceIn(0, dialCameras.size) }

    val hints = remember { ctx.getSharedPreferences(HINTS, Context.MODE_PRIVATE) }
    val showSwipeHint = remember { !hints.getBoolean(KEY_SWIPE_HINT, false) }
    DisposableEffect(Unit) { onDispose { hints.edit().putBoolean(KEY_SWIPE_HINT, true).apply() } }

    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(LumaColors.NightTop, LumaColors.NightMid, LumaColors.NightBottom),
                    center = Offset(size.width / 2, size.height * 0.35f),
                    radius = size.maxDimension * 0.75f,
                ),
            )
        },
    ) {
        val dialHeight = maxHeight * 0.12f + ArcCenterY
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                LumaIconButton(LumaIcon.Back, stringResource(UiR.string.action_back), onBack)
                Spacer(Modifier.weight(1f))
                ShareMenu(
                    onSave = {
                        current?.let { item ->
                            vm.save(item) { r ->
                                toast.show(
                                    when (r) {
                                        is LumaResult.Ok -> ctx.getString(R.string.set_saved)
                                        is LumaResult.Err -> ctx.getString(R.string.set_save_failed, r.error.localizedText(ctx))
                                    },
                                )
                            }
                        }
                    },
                    onShare = { current?.let(vm::shareIntent)?.let(ctx::startActivity) },
                )
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 44.dp),
                pageSpacing = 14.dp,
                key = { items[it].key },
            ) { page ->
                val item = items[page]
                ItemPage(
                    item = item,
                    cameras = cameras,
                    file = vm::file,
                    videoFile = vm::videoFile,
                    onDelete = { vm.delete(item) },
                    onOpenTiles = { list, i -> tiles = list to i },
                    onRetry = vm::retry,
                )
            }
            PageDots(items.size, pager.currentPage, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp))
            if (showSwipeHint && items.isNotEmpty()) SwipeHint(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
            Spacer(Modifier.height(dialHeight + 36.dp))
        }

        AnimatedVisibility(
            visible = undoVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dialHeight + 8.dp),
        ) {
            Row(
                Modifier.background(Color.Black.copy(alpha = 0.6f), LumaShapes.Pill).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.set_deleted), style = LumaType.Button, color = Color.White)
                Text(stringResource(R.string.set_undo), style = LumaType.Button.copy(fontWeight = FontWeight.Black), color = LumaColors.PopSunny, modifier = Modifier.clickable { vm.undoDelete() })
            }
        }

        ArcCameraSelector(
            cameras = dialCameras,
            selectedIndex = dialIndex,
            recording = false,
            onSelect = { dialIndex = it },
            onFocusChange = { _, _ -> },
            onShutterTap = {
                val cam = dialCameras.getOrNull(dialIndex)
                val item = current
                when {
                    cam == null -> onCreateCamera()
                    item != null -> vm.recreate(item, cam) { r ->
                        when (r) {
                            is LumaResult.Ok -> {
                                jumpToFirst = true
                                toast.show(ctx.getString(R.string.set_recreating, cam.localizedName(ctx)))
                            }
                            is LumaResult.Err -> toast.show(r.error.localizedText(ctx))
                        }
                    }
                }
            },
            onShutterDoubleTap = {},
            onShutterLongPress = {},
            showAddSlot = true,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dialHeight),
        )
    }

    tiles?.let { (list, start) -> GridTileViewer(list, start) { tiles = null } }
}

@Composable
private fun SwipeHint(modifier: Modifier) {
    val label = stringResource(R.string.set_swipe_hint)
    val lift by rememberInfiniteTransition(label = "swipeHint")
        .animateFloat(0f, -8f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "swipeHintLift")
    Box(modifier.offset(y = lift.dp).semantics { contentDescription = label }.graphicsLayer { rotationZ = 90f }) {
        LumaIconGlyph(LumaIcon.Back, Color.White.copy(alpha = 0.7f), size = 22.dp)
    }
}
```

- [ ] **Step 6: Route**

`LumaNavHost`: add `const val SET = "set/{id}"` and `fun set(id: Long) = "set/$id"` to `Routes`, restore imports `androidx.navigation.NavType`, `androidx.navigation.navArgument`, `com.luma.feature.gallery.set.PhotoSetScreen`, and:

```kotlin
        composable(Routes.GALLERY) {
            GalleryScreen(graph = app, onBack = { nav.popBackStack() }, onOpenSet = { nav.navigate(Routes.set(it)) })
        }
        composable(Routes.SET, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            PhotoSetScreen(
                graph = app,
                setId = entry.arguments!!.getLong("id"),
                onBack = { nav.popBackStack() },
                onCreateCamera = { nav.navigate(Routes.CREATE_CAMERA) },
            )
        }
```

- [ ] **Step 7: Build and run the Review Focus checks on device**

Run: `.\gradlew.bat installDebug --console=plain` → `BUILD SUCCESSFUL`.
On the device:
1. Open a set: neighbours peek left/right; dots update; the up-arrow hint shows only on the first visit.
2. Cutout page shows the checkerboard; a grid page shows a 3×3 board, tapping a tile opens the tile pager (`2 / 9`); a GIF animates; a video original shows its poster and plays on tap.
3. Dial on a photo offers Cutout / Grid (+ effect customs) and the "+" slot; on a video original also GIF. Pick Cutout → toast “Making your Cutout…”, a spinner card appears first and becomes the cutout; the set jumps to the top of the gallery.
4. Fling a page up → “Deleted · Undo”; Undo restores it; fling again and wait 5 s → gone; delete the original → other items stay and the card remains in the gallery.
5. Delete every item in a set → after the undo window the screen closes and the card is gone.
6. Re-create on a page whose source can't be decoded (delete the original, then re-create from the original-derived cutout of a video set) → failed card with reason and Retry; no crash.
7. Share → Save to photos → “Saved to your photos”; Share to… opens the system sheet.
`adb logcat -d -s AndroidRuntime:E` is empty.

- [ ] **Step 8: Commit**

```powershell
git add -A feature/gallery app
git commit -m "feat(gallery): photo set pager with swipe-up delete, undo, share and re-create dial" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

---

### Task 9: Documentation and full-flow verification

**Files:**
- Modify: `AGENTS.md`, `docs/develop/plan/android-implementation-guide.md`, `README.md`

- [ ] **Step 1: Docs**

- `AGENTS.md` → Build list: add `` - `python docs/database/verify_migrations.py`: check schema.sql against Migrations.kt (run after any schema edit). `` and in Testing Guidelines replace the sqlite-only line with “Run `sqlite3 :memory: < docs/database/schema.sql` and `python docs/database/verify_migrations.py` after any schema edit.”
- Implementation guide module tree: remove `reveal/`, `studio-gif/`, `studio-splitter/`, `studio-video/`; `gallery/` comment → `# 图库：照片集合（原图为起点）、官方/用户相册、集合详情与再创作`; `core/ui` comment → add `、相机轮盘（相机页与集合详情共用）`; `core/designsystem` comment → add `、贴纸素材、神灯动画`. In §1 item 5 replace the sentence listing the workbenches with “图库以原图为起点组织为照片集合，可在集合内用相机轮盘再创作；切图 / GIF / 抽帧工作台已移除。”
- `README.md` features list: replace the four “Studio” bullets with “**照片集合图库**：每张原图开启一个集合，任何一张都能用其他相机再创作；官方风格相册 + 自建相册；拍照后神灯动画收入图库。”

- [ ] **Step 2: Full verification**

Run: `python docs/database/verify_migrations.py` → `OK: schema v3 and migrations agree`
Run: `.\gradlew.bat :core:model:test :core:common:test :core:image:testDebugUnitTest :core:designsystem:testDebugUnitTest :core:sensor:testDebugUnitTest installDebug --console=plain` → `BUILD SUCCESSFUL`, all tests pass.
On device, in English then Chinese: capture → genie → gallery card → set pager → re-create (cutout, grid) → swipe-up delete → undo → delete original → whole-set delete → create / add / remove / rename / delete album → import. No `AndroidRuntime:E` lines.

- [ ] **Step 3: Commit**

```powershell
git add AGENTS.md docs README.md
git commit -m "docs: photo-set gallery, migration verifier and removed studios" -m "Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```

