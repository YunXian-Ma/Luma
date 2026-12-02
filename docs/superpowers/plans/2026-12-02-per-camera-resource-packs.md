# Per-Camera Resource Packs Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the combined camera resource archive with one independently downloadable, manifest-free ZIP per camera.

**Architecture:** Each `cameraKey` has its own source folder and archive with fixed filenames. The app source opens only the requested camera pack; the installer validates and installs that one camera's image and optional prompt. Unlocking is coordinated so the camera is marked unlocked only after its pack installs successfully; applying remains separate.

**Tech Stack:** Kotlin, Android/Gradle asset packaging, AndroidX SQLite, Jetpack Compose, JUnit, Robolectric.

**Spec:** [2026-12-02-per-camera-resource-packs-design.md](../specs/2026-12-02-per-camera-resource-packs-design.md)

## Global Constraints

- Each camera is one ZIP; no package or catalog `manifest.json`.
- AI ZIP contents are exactly `reference.png` and `prompt.txt`; sticker ZIP contents are exactly `background.jpg`.
- Download only the selected camera after the unlock action; mark it unlocked only after successful installation.
- Applying a downloaded/unlocked camera remains a separate user action.
- Never download or install all camera packages during application startup.

## Review Focus

- A ZIP containing another camera's files or an unexpected file must be rejected; test exact per-camera entry sets.
- An AI ZIP with a missing/blank prompt or invalid reference image must fail installation and leave the camera locked; test both invalid cases.
- A sticker ZIP must not provide a prompt, and an AI ZIP must not provide a sticker background; test both package types.
- A download failure must not persist unlock state; a successful download must precede the unlock write; test call order and failure.
- Installed prompt sidecars must survive app restarts and orphan cleanup; test lookup from private storage and keep the sidecar under a nested assets directory.

---

### Task 1: Create One Archive per Camera

**Files:**
- Move: existing images into `feature/gallery/resource-packs/<cameraKey>/`
- Create: `feature/gallery/resource-packs/ai-summer-cartoon/prompt.txt`
- Create: `feature/gallery/resource-packs/ai-sakura-city/prompt.txt`
- Create: `feature/gallery/resource-packs/ai-tropical-island/prompt.txt`
- Modify: `feature/gallery/resource-packs/README.md`
- Delete: `feature/gallery/resource-packs/default-v1/manifest.json` and its combined-category directory layout
- Modify: `feature/gallery/build.gradle.kts`
- Modify: `feature/gallery/src/test/kotlin/com/luma/feature/gallery/StickerBackgroundResourcesTest.kt`

**Interfaces:**
- Each source folder contains only the fixed files for its `cameraKey`.
- Gradle task `PackageCameraResourcePacksTask` has `sourceDirectory: DirectoryProperty` (`@InputDirectory`) and `outputDirectory: DirectoryProperty` (`@OutputDirectory`); task name is `packageCameraResourcePacks`.
- The task writes one APK asset at `camera-packs/<cameraKey>.zip` for each immediate camera folder; archive entries are relative to that folder and do not include a manifest.

- [ ] **Step 1: Write package tests**

  Update `StickerBackgroundResourcesTest.resourcePacksContainOnlyFixedCameraSpecificFiles` to open each of the six `camera-packs/<cameraKey>.zip` assets. Assert that AI packs contain exactly `reference.png` and nonblank `prompt.txt`; sticker packs contain exactly `background.jpg`; no pack contains `manifest.json` or another camera's files. Keep the existing image-dimension checks.

- [ ] **Step 2: Run the focused test and confirm it fails**

  Run: `./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*'`

  Expected: FAIL because the generated asset is still one combined ZIP rather than six camera-keyed archives.

- [ ] **Step 3: Move assets and implement `packageCameraResourcePacks`**

  Move the existing AI reference images and sticker backgrounds into their camera-keyed folders. Move each AI prompt from the old manifest to that camera's `prompt.txt`. Implement a Gradle task that discovers camera folders and writes one ZIP per folder; register its output directory as generated Android assets. Remove the old combined-package task.

- [ ] **Step 4: Run the focused package test**

  Run: `./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*'`

  Expected: PASS; all six archives have the exact expected entries and dimensions.

- [ ] **Step 5: Commit the per-camera package sources**

  ```bash
  git add feature/gallery/build.gradle.kts feature/gallery/resource-packs feature/gallery/src/test/kotlin/com/luma/feature/gallery/StickerBackgroundResourcesTest.kt
  git commit -m "feat(gallery): package camera resources individually"
  ```

### Task 2: Install a Single Camera Pack

**Files:**
- Modify: `app/src/main/kotlin/com/luma/app/CameraResourcePackInstaller.kt`
- Modify: `app/src/test/kotlin/com/luma/app/CameraResourcePackInstallerTest.kt`
- Modify: `app/src/main/kotlin/com/luma/app/LumaApplication.kt`
- Delete: `app/src/main/kotlin/com/luma/app/BundledCameraAssetInstaller.kt`
- Delete: `app/src/test/kotlin/com/luma/app/BundledCameraAssetInstallerTest.kt`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/dao/CameraAssetDao.kt`
- Retain: `core/data/src/main/kotlin/com/luma/core/data/processor/RemoteWorkflowImageRenderer.kt`

**Interfaces:**
- `CameraResourcePackSource.open(cameraKey: String): InputStream`
- `CameraResourcePackInstaller.install(cameraKey: String): LumaResult<Unit>`
- Asset lookup resolves one `CameraAsset` by `cameraKey`; production lookup uses `CameraProfileDao.getByKey` and `CameraAssetDao.getForCameraProfile`.
- `CameraPackPromptSource(store: LumaFileStore): AIReferencePromptSource` reads `assets/camera-pack-prompts/<assetId>.txt`.
- `AIReferencePromptSource.promptFor(assetId: Long): String?` reads `assets/camera-pack-prompts/<assetId>.txt`; the sidecar lives in a nested directory so top-level asset orphan scanning does not delete it.
- The mock source opens only `camera-packs/<cameraKey>.zip`.

- [ ] **Step 1: Write installer tests for camera isolation**

  Rewrite `CameraResourcePackInstallerTest` with `installsOnlyRequestedAiPackAndLoadsItsPrompt`, `installsOnlyRequestedStickerBackgroundWithoutPrompt`, `rejectsUnexpectedEntriesAndInvalidImages`, and `installedPromptSidecarIsNotSelectedAsAnOrphan`. Assert unrelated camera files remain absent.

- [ ] **Step 2: Run the installer tests and confirm they fail**

  Run: `./gradlew :app:testDebugUnitTest --tests '*CameraResourcePackInstallerTest*'`

  Expected: FAIL because the source and installer still read a combined manifest package.

- [ ] **Step 3: Implement keyed source, installer, and prompt lookup**

  Change the source to accept a camera key. Resolve that key to one database asset record, then require exactly the entry names allowed by `AssetKind`: AI reference `reference.png` plus `prompt.txt`, or sticker background `background.jpg`. Validate prompt nonblankness, image decoding and dimensions, reject all extra entries, and install only that camera's image and prompt sidecar. Remove manifest parsing and the aggregate `CameraResourcePackCatalog`.

- [ ] **Step 4: Remove eager installation from application startup**

  In `LumaApplication`, construct the keyed installer and file-backed prompt source but do not call `install` during `onCreate`. Add `CameraAssetDao.getForCameraProfile(profileId)` for resolving the single asset associated with a camera. Keep the existing renderer's asset-ID and prompt-source contracts.

- [ ] **Step 5: Run installer and renderer tests**

  Run: `./gradlew :app:testDebugUnitTest --tests '*CameraResourcePackInstallerTest*' :core:data:testDebugUnitTest --tests '*RemoteWorkflowImageRendererTest*'`

  Expected: PASS; a camera install cannot affect another camera's files or prompt.

- [ ] **Step 6: Commit single-camera installation**

  ```bash
  git add app/src/main/kotlin/com/luma/app/CameraResourcePackInstaller.kt app/src/test/kotlin/com/luma/app/CameraResourcePackInstallerTest.kt app/src/main/kotlin/com/luma/app/LumaApplication.kt app/src/main/kotlin/com/luma/app/BundledCameraAssetInstaller.kt app/src/test/kotlin/com/luma/app/BundledCameraAssetInstallerTest.kt core/database/src/main/kotlin/com/luma/core/database/dao/CameraAssetDao.kt
  git commit -m "feat(app): install camera packs on demand"
  ```

### Task 3: Download Before Unlocking

**Files:**
- Create: `core/data/src/main/kotlin/com/luma/core/data/repository/CameraPackUnlocker.kt`
- Test: `core/data/src/test/kotlin/com/luma/core/data/repository/CameraPackUnlockerTest.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/di/LumaGraph.kt`
- Modify: `app/src/main/kotlin/com/luma/app/LumaApplication.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/CamerasViewModel.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/CamerasScreen.kt`
- Modify: `feature/camera/src/main/res/values/strings.xml`
- Modify: `feature/camera/src/main/res/values-zh/strings.xml`

**Interfaces:**
- `CameraPackUnlocker(installPack: suspend (String) -> LumaResult<Unit>, markUnlocked: suspend (Long) -> LumaResult<Unit>)`
- `CameraPackUnlocker.unlock(camera: CameraProfile): LumaResult<Unit>` installs by `camera.key`; it calls `markUnlocked(camera.id)` only after installation returns `LumaResult.Ok`.
- `LumaGraph.cameraPackUnlocker: CameraPackUnlocker`
- `CamerasViewModel.unlock(camera, onFailure, onSuccess)` reports completion only after installation and the unlock write both succeed.

- [ ] **Step 1: Write `CameraPackUnlockerTest`**

  Test successful order (`install` before unlock) and failed installation (unlock callback is never invoked and the install error is returned).

- [ ] **Step 2: Run the unlock tests and confirm they fail**

  Run: `./gradlew :core:data:testDebugUnitTest --tests '*CameraPackUnlockerTest*'`

  Expected: FAIL because no pack-before-unlock coordinator exists.

- [ ] **Step 3: Implement `CameraPackUnlocker` and wire `LumaGraph`**

  Add the coordinator to `core:data`; provide it from `LumaApplication` using the single-pack installer and `CameraRepository.unlock`.

- [ ] **Step 4: Gate UI success on the completed download**

  Make the camera manager invoke the coordinator after its existing unlock confirmation. Keep the dialog visible with localized download progress while installation runs; show the success toast and close only on success. On failure, surface the existing localized `LumaError`, close the dialog, and leave the camera locked. Keep the apply switch separate.

  Update the localized online-AI consent text to describe the actual payload: the on-device person cutout, selected reference image, and resource-pack prompt.

- [ ] **Step 5: Run focused unlock and camera tests**

  Run: `./gradlew :core:data:testDebugUnitTest --tests '*CameraPackUnlockerTest*' :feature:camera:testDebugUnitTest :app:compileDebugKotlin`

  Expected: PASS; no UI path can persist unlock before the selected package is installed.

- [ ] **Step 6: Commit download-gated unlocking**

  ```bash
  git add core/data/src/main/kotlin/com/luma/core/data/repository/CameraPackUnlocker.kt core/data/src/test/kotlin/com/luma/core/data/repository/CameraPackUnlockerTest.kt core/data/src/main/kotlin/com/luma/core/data/di/LumaGraph.kt app/src/main/kotlin/com/luma/app/LumaApplication.kt feature/camera/src/main/kotlin/com/luma/feature/camera/CamerasViewModel.kt feature/camera/src/main/kotlin/com/luma/feature/camera/CamerasScreen.kt feature/camera/src/main/res/values/strings.xml feature/camera/src/main/res/values-zh/strings.xml
  git commit -m "feat(camera): download packs before unlocking"
  ```

### Task 4: Update Documentation and Verify End to End

**Files:**
- Modify: `README.md`
- Modify: `docs/database/database-design.md`
- Modify: `feature/gallery/resource-packs/README.md`
- Modify: `docs/superpowers/specs/2026-12-01-bundled-camera-catalog-design.md`
- Modify: `docs/superpowers/plans/2026-12-01-bundled-camera-catalog.md`
- Verify: `docs/database/schema.sql`
- Verify: `docs/database/verify_migrations.py`

- [ ] **Step 1: Replace combined-manifest documentation**

  Document one ZIP per camera, fixed internal filenames, keyed source lookup, and unlock-after-download behavior. Mark the earlier combined `default-v1` manifest approach as superseded; retain the current schema v8 and AI/sticker separation.

- [ ] **Step 2: Run all unit tests and database checks**

  Run:

  ```bash
  ./gradlew testDebugUnitTest
  python3 docs/database/verify_migrations.py
  sqlite3 :memory: < docs/database/schema.sql
  git diff --check
  ```

  Expected: all tests and database checks pass; the older catalog plan clearly marks its combined-pack text as superseded, and no combined ZIP is included in Android assets.

- [ ] **Step 3: Build and verify privacy manifests**

  Run: `./gradlew :app:assembleDebug :app:verifyDebugPrivacy :app:verifyReleasePrivacy`

  Expected: APK contains per-camera archives; Debug build and both privacy checks pass.

- [ ] **Step 4: Commit documentation and final verification**

  ```bash
  git add README.md docs/database/database-design.md feature/gallery/resource-packs/README.md docs/superpowers/specs/2026-12-01-bundled-camera-catalog-design.md docs/superpowers/plans/2026-12-01-bundled-camera-catalog.md docs/superpowers/specs/2026-12-02-per-camera-resource-packs-design.md docs/superpowers/plans/2026-12-02-per-camera-resource-packs.md
  git commit -m "docs(camera): document per-camera resource packs"
  ```
