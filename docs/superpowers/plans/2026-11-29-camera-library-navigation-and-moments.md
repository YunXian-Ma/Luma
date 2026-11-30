# Camera and Library Navigation, Photos, and Moments Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep the camera as an independent full-screen destination and build a photo-first library with date-grouped originals and local time-based event collections.

**Architecture:** Keep the outer app navigation responsible for the camera, library shell, and custom-camera creation. Put the four library tabs and their detail routes in a nested library NavHost so tab changes never navigate through or recreate the camera. Add one reactive root-original photo query, share pure Kotlin date/event grouping rules between Photos and Moments, and leave the database schema unchanged.

**Tech Stack:** Kotlin 2.4.10, Jetpack Compose, Navigation Compose, AndroidX SQLite bundled, Kotlin Flow, JUnit 4, Python `sqlite3` migration verifier.

**Spec:** `docs/superpowers/specs/2026-11-29-camera-library-navigation-and-moments-design.md`

## Global Constraints

- Keep all media data local; do not add accounts, cloud sync, remote image URLs, or network permissions.
- Do not alter or overwrite captured/imported originals; library actions navigate to existing photo sets.
- Do not add a database schema change or migration for computed time collections.
- `:app` owns navigation; `:feature:*` modules depend only on `:core:*` and `:service:*`; `:core:*` never depends on a feature module.
- Do not add user-facing Kotlin literals; English and Chinese strings belong in their module's `res/values/strings.xml` and `res/values-zh/strings.xml`.
- Camera stays the cold-start screen and has no library bottom bar; only the library shell shows Photos, Gallery, Moments, and Me.
- Do not add sound playback or change device-wide sound settings.
- Annual and weekend collections use `captured_at ?: created_at`; continuous collections use camera-origin images with a non-null `captured_at`, at least 2 photos, gaps no greater than 2 hours, and total span no greater than 12 hours; continuous groups may cross midnight.
- Event cards open event photo grids; selecting a photo opens its photo set at that original.
- Keep all current workspace changes and this work uncommitted.

## Review Focus

- A root original deleted between list rendering and tap must show an unavailable state and must not open another item; test the missing ID in Task 3.
- Local midnight and timezone offsets must not split or merge the wrong day/weekend; test these in Task 1.
- Picker imports with null `captured_at` must use `created_at` for Photos/year/weekend but must not become false continuous bursts; test these in Tasks 1 and 2.
- Continuous burst boundary equality must be inclusive and deterministic; test 2-hour and 12-hour exact limits, plus one millisecond beyond, in Task 1.
- Returning from library detail and switching its tabs must not bring the camera into the library stack; verify nested navigation and system back in Tasks 5 and 7.

---

## File Map

| Area | Create | Modify |
|---|---|---|
| Domain | `core/model/src/main/kotlin/com/luma/core/model/photoset/PhotoTimeline.kt`, `core/model/src/test/kotlin/com/luma/core/model/photoset/PhotoTimelineTest.kt` | `core/model/src/main/kotlin/com/luma/core/model/photoset/PhotoSetItems.kt`, `core/model/src/test/kotlin/com/luma/core/model/photoset/PhotoSetItemsTest.kt` |
| Database/data | — | `core/database/src/main/kotlin/com/luma/core/database/dao/MediaAssetDao.kt`, `core/data/src/main/kotlin/com/luma/core/data/repository/MediaRepository.kt`, `docs/database/verify_migrations.py` |
| Photos UI | `feature/gallery/src/main/kotlin/com/luma/feature/gallery/PhotosScreen.kt` | `feature/gallery/src/main/res/values/strings.xml`, `feature/gallery/src/main/res/values-zh/strings.xml`, `feature/gallery/src/main/kotlin/com/luma/feature/gallery/set/PhotoSetScreen.kt` |
| Moments UI | `feature/gallery/src/main/kotlin/com/luma/feature/gallery/MomentDetailScreen.kt` | `feature/gallery/src/main/kotlin/com/luma/feature/gallery/MomentsScreen.kt`, both gallery string files |
| Navigation | `app/src/main/kotlin/com/luma/app/LibraryNavHost.kt` | `app/src/main/kotlin/com/luma/app/LumaNavHost.kt` |
| Theme and docs | — | `feature/settings/src/main/kotlin/com/luma/feature/settings/ProfileScreen.kt`, `README.md`, `docs/develop/plan/android-implementation-guide.md` |

The `luma.android.feature` convention plugin already supplies `:core:data` and `:core:designsystem` to feature modules; do not add duplicate dependencies.

## Task 1: Add Pure Photo and Event Timeline Rules

**Files:**
- Create: `core/model/src/main/kotlin/com/luma/core/model/photoset/PhotoTimeline.kt`
- Create: `core/model/src/test/kotlin/com/luma/core/model/photoset/PhotoTimelineTest.kt`

**Interfaces:**
- Produces `PhotoTimelineEntry(asset: MediaAsset, photoSetId: Long, sourceTime: Long)`.
- Produces `TimeMomentKind { YEAR, WEEKEND, CONTINUOUS }`.
- Produces `TimeMoment(key: String, kind: TimeMomentKind, startTime: Long, endTime: Long, photos: List<PhotoTimelineEntry>)`, where start/end are the earliest/latest contained photo timestamps.
- Produces `groupPhotosByLocalDate(photos: List<PhotoTimelineEntry>, zone: ZoneId): Map<LocalDate, List<PhotoTimelineEntry>>`, with dates and photos both newest-first and ties broken by descending asset ID.
- Produces `groupTimeMoments(photos: List<PhotoTimelineEntry>, zone: ZoneId): List<TimeMoment>`. Output groups are partitionable by kind and sorted newest-first within each kind.

- [ ] **Step 1: Add failing date and event grouping tests**

Add model fixtures with explicit source times, origins, media kinds, and set IDs. Define a fixture helper in `PhotoTimelineTest` that constructs a `MediaAsset` with `kind`, `origin`, `capturedAt`, `createdAt`, and `photoSetId`, then wraps it in `PhotoTimelineEntry`. Cover same-day ordering, Los Angeles local midnight, Saturday/Sunday grouping, year boundaries, imported timestamp fallback, no single-photo burst, exact and over-limit burst gaps/spans, cross-midnight bursts, and stable asset-ID ties.

```kotlin
private fun entry(
    id: Long,
    at: String,
    origin: OriginKind = OriginKind.CAMERA,
    kind: MediaKind = MediaKind.IMAGE,
): PhotoTimelineEntry {
    val time = Instant.parse(at).toEpochMilli()
    val asset = MediaAsset(
        id = id,
        kind = kind,
        origin = origin,
        storagePath = "$id.jpg",
        thumbnailPath = null,
        mimeType = when (kind) {
            MediaKind.IMAGE -> "image/jpeg"
            MediaKind.VIDEO -> "video/mp4"
            MediaKind.GIF -> "image/gif"
        },
        widthPx = 1,
        heightPx = 1,
        durationMs = null,
        fileSizeBytes = 1,
        capturedAt = time.takeIf { origin == OriginKind.CAMERA },
        createdAt = time,
        photoSetId = id,
    )
    return PhotoTimelineEntry(asset = asset, photoSetId = id, sourceTime = time)
}

@Test
fun continuousGroupsIncludeExactLimitsButSplitBeyondThem() {
    val photos = listOf(
        entry(id = 3, at = "2026-06-02T12:00:00Z"),
        entry(id = 2, at = "2026-06-02T10:00:00Z"),
        entry(id = 1, at = "2026-06-02T00:00:00Z"),
    )

    val bursts = groupTimeMoments(photos, ZoneId.of("UTC"))
        .filter { it.kind == TimeMomentKind.CONTINUOUS }

    assertEquals(listOf(listOf(2L, 3L)), bursts.map { it.photos.map { p -> p.asset.id } })
}
```

- [ ] **Step 2: Run the focused test and confirm it fails**

Run: `.\gradlew.bat :core:model:test --tests "com.luma.core.model.photoset.PhotoTimelineTest" --console=plain`
Expected: FAIL because `PhotoTimeline`, `groupPhotosByLocalDate`, and `groupTimeMoments` do not yet exist.

- [ ] **Step 3: Implement the domain types and deterministic grouping**

In `PhotoTimeline.kt`, define the three types and both functions. Group annual and weekend moments from all original entries using `sourceTime` in `zone`; weekend keys use the local Saturday date. Build continuous events only from `OriginKind.CAMERA`, `MediaKind.IMAGE`, and entries whose `asset.capturedAt != null`. Sort burst candidates by timestamp then asset ID; start a new burst when `current.sourceTime - previous.sourceTime > 2.hours` or `current.sourceTime - first.sourceTime > 12.hours`; discard groups smaller than two. Use stable keys `year:<year>`, `weekend:<saturday-date>`, and `continuous:<first-asset-id>`. Sort each kind by latest contained photo time descending, then key. Sort `groupPhotosByLocalDate` keys and contents newest-first, breaking timestamp ties by descending asset ID.

```kotlin
data class PhotoTimelineEntry(
    val asset: MediaAsset,
    val photoSetId: Long,
    val sourceTime: Long,
)

enum class TimeMomentKind { YEAR, WEEKEND, CONTINUOUS }

data class TimeMoment(
    val key: String,
    val kind: TimeMomentKind,
    val startTime: Long,
    val endTime: Long,
    val photos: List<PhotoTimelineEntry>,
)
```

In `PhotoSetItems`, implement `originalPageIndex` by returning the index of the `PhotoSetItem.Original` whose asset ID equals `assetId`, or null.

- [ ] **Step 4: Run all model tests**

Run: `.\gradlew.bat :core:model:test --console=plain`
Expected: PASS; exact two-hour and twelve-hour boundaries remain in one group, one-millisecond-over boundaries split, and imported media never creates a continuous group.

## Task 2: Expose Only Existing Root Originals as a Reactive Photo Stream

**Files:**
- Modify: `core/database/src/main/kotlin/com/luma/core/database/dao/MediaAssetDao.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/repository/MediaRepository.kt`
- Modify: `docs/database/verify_migrations.py`

**Interfaces:**
- Produces `MediaAssetDao.observeOriginalPhotos(): Flow<List<PhotoTimelineEntry>>`.
- Produces `MediaRepository.observeOriginalPhotos(): Flow<List<PhotoTimelineEntry>>`.
- The query joins `photo_set.root_media_asset_id` to `media_asset.media_asset_id`, accepts `MediaKind.IMAGE` plus `OriginKind.CAMERA`/`PICKER`, and orders by `COALESCE(captured_at, created_at) DESC, media_asset_id DESC`.

- [ ] **Step 1: Extend the migration verifier with a failing original-photo query assertion**

Add video and GIF asset rows plus roots to the existing fixture in `verify_migrations.py`; its current image fixtures already cover a camera root `(asset 1, set 1, capture time 100)`, a picker root with null `captured_at` `(asset 2, set 2, created time 400)`, a generated output, and a deleted root. Extract the SQL from `MediaAssetDao.observeOriginalPhotos()`, replace `$assetCols` with the verifier's already-qualified `media_cols`, bind image/camera/picker codes `(1, 0, 1)`, and execute against the verifier's current schema.

```python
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
rows = fresh.execute(asset_sql, (1, 0, 1)).fetchall()
original_photos = [(row[0], row[13], row[14]) for row in rows]
expected = [
    (2, 2, 400),
    (1, 1, 100),
]
if original_photos != expected:
    fail(f"original-photo query returned unexpected roots: {original_photos}")
```

- [ ] **Step 2: Run the verifier and confirm the new assertion fails**

Run: `python docs/database/verify_migrations.py`
Expected: FAIL with the missing `observeOriginalPhotos` query or the expected-vs-actual original roots mismatch; the existing schema/migration and moments assertions remain intact.

- [ ] **Step 3: Add the database Flow query and repository forwarding method**

Add `MediaAssetDao.observeOriginalPhotos()` using `db.observe`. Qualify `MEDIA_COLS` with alias `m` before adding the selected set ID and source timestamp, then map `toMedia()` and the two appended columns into `PhotoTimelineEntry`. Add the repository forwarding method and required `Flow`/model imports. In the verifier, parse this method's SQL and project each fetched row to `(row[0], row[13], row[14])` before comparing with the fixed expected tuples above.

```kotlin
fun observeOriginalPhotos(): Flow<List<PhotoTimelineEntry>> = db.observe { c ->
    val assetCols = "m.${MEDIA_COLS.replace(", ", ", m.")}"
    c.query(
        """SELECT $assetCols, s.photo_set_id, COALESCE(m.captured_at, m.created_at)
           FROM media_asset m
           JOIN photo_set s ON s.root_media_asset_id = m.media_asset_id
           WHERE m.media_kind = ? AND m.origin_kind IN (?, ?)
           ORDER BY COALESCE(m.captured_at, m.created_at) DESC, m.media_asset_id DESC""",
        listOf(MediaKind.IMAGE.code, OriginKind.CAMERA.code, OriginKind.PICKER.code),
    ) { row ->
        PhotoTimelineEntry(row.toMedia(), row.getLong(13), row.getLong(14))
    }
}
```

- [ ] **Step 4: Verify SQL fixtures and compile data/database modules**

Run: `python docs/database/verify_migrations.py`
Run: `.\gradlew.bat :core:database:compileDebugKotlin :core:data:compileDebugKotlin --console=plain`
Expected: both commands pass; no schema or migration version changes.

## Task 3: Build the Date-Grouped Photos Page and Correct Original Selection

**Files:**
- Create: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/PhotosScreen.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/set/PhotoSetScreen.kt`
- Modify: `feature/gallery/src/main/res/values/strings.xml`
- Modify: `feature/gallery/src/main/res/values-zh/strings.xml`
- Modify: `core/model/src/main/kotlin/com/luma/core/model/photoset/PhotoSetItems.kt`
- Modify: `core/model/src/test/kotlin/com/luma/core/model/photoset/PhotoSetItemsTest.kt`

**Interfaces:**
- Produces `PhotosScreen(graph: LumaGraph, onBack: () -> Unit, onOpenPhoto: (setId: Long, assetId: Long) -> Unit)`.
- Changes `PhotoSetScreen` to accept `initialAssetId: Long? = null`; no initial ID retains the existing default page, while a missing specified ID shows an unavailable state with a back action.
- `PhotosScreen` consumes `graph.media.observeOriginalPhotos()` and `groupPhotosByLocalDate`.

- [ ] **Step 1: Add a failing original-index test**

Extend `PhotoSetItemsTest` with an original among creation items and a missing ID. The existing `asset()` and `work()` fixture helpers construct valid `MediaAsset` and `WorkWithAssets` values.

```kotlin
@Test
fun originalPageIndexReturnsOnlyTheMatchingOriginal() {
    val creation = work(20, createdAt = 200, outputs = listOf(asset(21, 200)))
    val items = PhotoSetItems.order(original, listOf(creation))

    assertEquals(1, PhotoSetItems.originalPageIndex(items, original.id))
    assertNull(PhotoSetItems.originalPageIndex(items, 999L))
}
```

- [ ] **Step 2: Run the focused test and confirm it fails**

Run: `.\gradlew.bat :core:model:test --tests "com.luma.core.model.photoset.PhotoSetItemsTest" --console=plain`
Expected: FAIL because `originalPageIndex` is not implemented.

- [ ] **Step 3: Add the original-index helper and one-time pager initialization**

Implement `originalPageIndex`. In `PhotoSetScreen`, declare `var initialSelectionHandled by remember(initialAssetId) { mutableStateOf(false) }`. Wait until nullable `loaded` is non-null, then resolve the initial asset ID once. Scroll only if its matching original exists; if a non-null ID cannot be found, show a localized unavailable state and back action instead of the default pager item. Do not mark the initial selection complete while data is still loading.

```kotlin
var initialSelectionHandled by remember(initialAssetId) { mutableStateOf(false) }
LaunchedEffect(loaded, initialAssetId) {
    if (!initialSelectionHandled && loaded != null) {
        initialAssetId?.let { assetId ->
            PhotoSetItems.originalPageIndex(loaded.orEmpty(), assetId)?.let(pager::scrollToPage)
        }
        initialSelectionHandled = true
    }
}
```

- [ ] **Step 4: Add the Photos screen's three-column local-date grid**

Observe the repository Flow with lifecycle collection; log read failures and expose a localized retry action rather than treating a failed load as an empty library. Make retry create a fresh collection by keying `remember(graph, retryToken)` to an incrementing local retry token. Render a full-width date/count header followed by three square image cells. Use `thumbnailPath ?: storagePath` with `graph.store.resolve`; a missing image uses a per-cell placeholder. A tap calls `onOpenPhoto(photo.photoSetId, photo.asset.id)`.

```kotlin
LazyVerticalGrid(
    columns = GridCells.Fixed(3),
    modifier = Modifier.fillMaxSize(),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    grouped.forEach { (day, photos) ->
        item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
            PhotoDayHeader(day = day, count = photos.size)
        }
        items(photos, key = { it.asset.id }) { photo ->
            PhotoThumbnail(graph, photo) { onOpenPhoto(photo.photoSetId, photo.asset.id) }
        }
    }
}
```

- [ ] **Step 5: Implement the day header and photo cell, then add localized screen states**

Define `PhotoDayHeader(day: LocalDate, count: Int)` and `PhotoThumbnail(graph: LumaGraph, photo: PhotoTimelineEntry, onClick: () -> Unit)` as private composables in `PhotosScreen.kt`. The cell resolves `photo.asset.thumbnailPath ?: photo.asset.storagePath`, uses `LocalMedia`, has a per-cell placeholder, and exposes a date/time content description. Add localized Photos title, empty state, loading error, retry, and unavailable-original strings.

- [ ] **Step 6: Run model tests and compile the gallery feature**

Run: `.\gradlew.bat :core:model:test :feature:gallery:compileDebugKotlin --console=plain`
Expected: PASS; opening a valid original selects it, missing IDs do not crash or select a different item, and Photos uses roots only.

## Task 4: Render Time Collections and Their Photo-Grid Detail

**Files:**
- Create: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/MomentDetailScreen.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/MomentsScreen.kt`
- Modify: `feature/gallery/src/main/res/values/strings.xml`
- Modify: `feature/gallery/src/main/res/values-zh/strings.xml`

**Interfaces:**
- Changes `MomentsScreen` to `MomentsScreen(graph: LumaGraph, onBack: () -> Unit, onOpenMoment: (key: String) -> Unit)`.
- Produces `MomentDetailScreen(graph: LumaGraph, momentKey: String, onBack: () -> Unit, onOpenPhoto: (setId: Long, assetId: Long) -> Unit)`.
- Both screens consume `graph.media.observeOriginalPhotos()`; the detail screen recomputes moments and finds the stable `momentKey`.

- [ ] **Step 1: Replace date-only set cards with kind-separated time collections**

In `MomentsScreen`, collect original entries, run `groupTimeMoments`, and render distinct Annual, Weekends, and Continuous sections. Within each section, use the domain's newest-first order. Use a large photo-cover year card, two-column weekend cards, and compact continuous-shot cards. Each card displays only its localized date/year/time range and photo count, and opens its event grid. If collection fails, log it and provide a retry that recreates the flow using a retry token; do not show an empty-state message for a read failure.

```kotlin
val moments = groupTimeMoments(photos, ZoneId.systemDefault())
val years = moments.filter { it.kind == TimeMomentKind.YEAR }
val weekends = moments.filter { it.kind == TimeMomentKind.WEEKEND }
val continuous = moments.filter { it.kind == TimeMomentKind.CONTINUOUS }
```

- [ ] **Step 2: Add the event photo-grid detail**

Create `MomentDetailScreen`. Recompute the same grouped moments from the current Flow, locate `momentKey`, and render only its original photo entries in a date-independent grid. Tapping one calls `onOpenPhoto(photoSetId, assetId)`. If the event disappeared after deletion, show a localized unavailable state with a back action; do not silently open a different event. Log read failures and provide the same retry behavior as MomentsScreen.

- [ ] **Step 3: Add localized section labels, event date formats, empty/error states, and accessibility descriptions**

Use the system locale and current timezone for presentation. Add all copy in English and Chinese gallery string resources.

- [ ] **Step 4: Compile and run the domain tests**

Run: `.\gradlew.bat :core:model:test :feature:gallery:compileDebugKotlin --console=plain`
Expected: PASS; year/weekend/burst cards use distinct layouts and an event-key miss remains recoverable.

## Task 5: Separate Camera and Library Navigation

**Files:**
- Create: `app/src/main/kotlin/com/luma/app/LibraryNavHost.kt`
- Modify: `app/src/main/kotlin/com/luma/app/LumaNavHost.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/GalleryScreen.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/set/PhotoSetScreen.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/PhotosScreen.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/MomentsScreen.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/MomentDetailScreen.kt`
- Modify: `feature/settings/src/main/kotlin/com/luma/feature/settings/ProfileScreen.kt`

**Interfaces:**
- Outer `LumaNavHost` handles `camera`, `library`, and `create-camera`; `CameraScreen.onOpenGallery` navigates to `library`.
- `LibraryNavHost(app: LumaApplication, onBackToCamera: () -> Unit, onCreateCamera: () -> Unit)` owns four library tabs and nested `album`, `set`, and `moment` detail routes.
- The library starts on Gallery. Its child NavController switches among Photos, Gallery, Moments, and Me; detail routes hide the bottom bar.
- Photos and event-detail callbacks use `onOpenPhoto(setId, assetId)` and navigate to `set/{id}?assetId={assetId}`.

- [ ] **Step 1: Create the library NavHost and move the bottom bar into it**

Move `Tab`, tab route definitions, and `LumaBottomBar` out of the outer camera navigation. Create a nested NavHost with Gallery as `startDestination`; include all four tabs and current album/set/create-camera callbacks. Add a single library-shell BackHandler that delegates to `onBackToCamera` while the child controller is at any one of the four tab roots.

```kotlin
val entry by nav.currentBackStackEntryAsState()
val currentRoute = entry?.destination?.route
val libraryRootRoutes = setOf("gallery", "photos", "moments", "profile")
val atLibraryRoot = currentRoute != null && currentRoute in libraryRootRoutes
BackHandler(enabled = atLibraryRoot, onBack = onBackToCamera)
```

In the same file, define the child destinations as `gallery`, `photos`, `moments`, `profile`, `album/{ref}`, `set/{id}?assetId={assetId}`, and `moment/{key}`. Keep the four root routes in a set. Enable the library BackHandler when `currentRoute` is any root route; detail routes use normal nested back navigation. For tab selection, use:

```kotlin
nav.navigate(next.route) {
    popUpTo("gallery") { saveState = true }
    launchSingleTop = true
    restoreState = true
}
```

- [ ] **Step 2: Reduce the outer NavHost to camera, library shell, and camera creation**

Keep Camera as `startDestination`. `onOpenGallery` navigates to the Library route. Keep `CREATE_CAMERA` on the outer controller so the same creation flow works from camera and a set detail, and popping it returns to the previous outer destination.

- [ ] **Step 3: Preserve selection and state across library destinations**

Use `popUpTo("gallery") { saveState = true }`, `launchSingleTop = true`, and `restoreState = true` for child tab switching. Keep album/set/moment details on the child stack. Add a back-to-camera button to each library root page header; hide the library bottom bar on every detail. The library-shell BackHandler delegates to `onBackToCamera` on any of the four tab roots, and allows normal child-stack popping on detail routes.

- [ ] **Step 4: Wire exact photo and event destinations**

Add an optional nullable `Long` `assetId` query argument to the set route. Route card taps from Photos and MomentDetail to the correct set ID and original asset ID; route event cards to `moment/{key}`. Preserve existing album references and set-only callers.

- [ ] **Step 5: Compile app and feature modules**

Run: `.\gradlew.bat :app:compileDebugKotlin :feature:gallery:compileDebugKotlin :feature:settings:compileDebugKotlin --console=plain`
Expected: PASS; no camera route appears in the library tab list, and detail routes do not show a bottom bar.

## Task 6: Apply the Photo-Led Minimal Theme and Update Documentation

**Files:**
- Modify: `feature/settings/src/main/kotlin/com/luma/feature/settings/ProfileScreen.kt`
- Modify: `README.md`
- Modify: `docs/develop/plan/android-implementation-guide.md`

**Interfaces:**
- Preserve `LumaLook.CARTOON` behavior.
- Changes `ProfileScreen` to `ProfileScreen(graph: LumaGraph, onBack: () -> Unit, onLookSelected: (LumaLook) -> Unit)`.
- `LumaLook.MINIMAL` uses existing local photo content for album/event covers and disables decorative stickers/sway; neutral empty placeholders remain when no image exists.

- [ ] **Step 1: Replace the Minimal theme's icon-only selection preview with a local photo preview**

Use `LumaGraph.media.observeOriginalPhotos()` in the Me screen to select the newest available original for the Minimal option's thumbnail. Resolve it through the existing file store and `LocalMedia`; if there is no photo, keep a neutral palette-colored placeholder. If loading fails, log the failure and keep the neutral preview rather than adding remote fallback imagery.

```kotlin
val preview by graph.media.observeOriginalPhotos()
    .map { it.firstOrNull() }
    .catch { error ->
        Log.e("LumaProfile", "Could not load theme preview photo", error)
        emit(null)
    }
    .collectAsStateWithLifecycle(initialValue = null)
```

- [ ] **Step 2: Verify theme behavior on every album and event surface**

Ensure real album/event photo content remains unchanged for both themes. Under Minimal, remove only decorative sticker overlays and sway; keep image crops, labels, selection, and accessibility descriptions. Do not change global system bars or photo exports.

- [ ] **Step 3: Update README and the implementation guide**

Replace descriptions that make Camera the Photos tab or define Moments as a date-only photo-set timeline. Document the independent camera/library navigation, original-only Photos, time-based event Moments, event detail behavior, and no-sound/no-network boundary.

- [ ] **Step 4: Check the documentation patch**

Run: `git diff --check`
Expected: exit code 0; no unrelated documentation sections are rewritten.

## Task 7: Integrated Regression and Connected-Device Verification

**Files:**
- No new source files; verify changes from Tasks 1–6.

**Interfaces:**
- This is the final acceptance gate; do not add features beyond the approved spec.

- [ ] **Step 1: Run all JVM unit tests, the database verifier, and privacy/build checks**

Run:

```powershell
python docs\database\verify_migrations.py
.\gradlew.bat testDebugUnitTest :core:model:test assembleDebug :app:verifyReleasePrivacy --console=plain
git diff --check
```

Expected: all commands exit 0; no migration version changes and no network/audio feature additions.

- [ ] **Step 2: Install the debug build without clearing app data**

Run: `.\gradlew.bat installDebug --console=plain`
Expected: the connected device installs/updates Luma while existing local albums and preferences remain.

- [ ] **Step 3: Verify camera-to-library and library back behavior on device**

Launch Luma and check: cold start is camera-only; gallery opens the library on Gallery; switch all four tabs; open an album, event, and photo set; return from each to the same tab; system back from the library root returns to camera. Confirm camera does not bind/rebind during tab changes.

- [ ] **Step 4: Verify photos, event collections, and theme on device**

Check captured and imported roots in Photos, grouped by the expected local day; tap a photo and verify its original is selected. Check annual/weekend/burst collections and event grids; check the Minimal theme uses local photos and remains neutral if no image is available. Verify album create/move/delete behavior remains unchanged.

- [ ] **Step 5: Reproduce the reported tab sound and capture evidence**

Keep device sound settings unchanged. Perform repeated library-tab switches and inspect actual process logs using the PID from `adb shell pidof com.luma.app` (do not use the app UID as a PID). Confirm no app audio playback is introduced and no tab-switch sound occurs; if a sound remains, record the exact transition and inspect its source before reporting.

## Handoff Notes

- Follow Tasks 1–7 in order because the UI consumes the domain and data interfaces defined earlier.
- Do not commit any task; the user requested this workspace remain uncommitted.
- Keep privacy-hardening, camera settings, and other existing uncommitted work intact.
