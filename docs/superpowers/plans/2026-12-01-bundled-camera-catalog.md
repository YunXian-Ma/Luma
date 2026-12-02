# Bundled Camera Catalog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace user-created cameras with a database-backed catalog of built-in AI and local sticker camera presets.

**Architecture:** Keep `camera_profile` as the single source for the dial, Gallery Cameras tab, unlock state, application state, and ordering. Seed three fixed-prompt `AI_CREATIVE` profiles and three `LOCAL_STICKER` profiles; install their bundled background files into app-private storage for the existing workflow engine. Remove the text-model camera architect and user-camera creation path while retaining the image-model capture renderer.

**Tech Stack:** Kotlin, AndroidX SQLite, Kotlin Serialization, Jetpack Compose, Android resources, ML Kit Selfie Segmentation, existing Ktor image-model adapter, JUnit/Robolectric.

**Spec:** [2026-12-01-bundled-camera-catalog-design.md](../specs/2026-12-01-bundled-camera-catalog-design.md)

## Current Per-Camera Resource-Pack Amendment

The approved [per-camera resource-pack design](../specs/2026-12-02-per-camera-resource-packs-design.md) supersedes any combined-package details in this historical catalog plan:

- AI workflows and existing AI work snapshots store `referenceImageAssetId`; prompts are not embedded in camera configuration. Schema v9 additionally aligns the AI preset names with their reference images without changing stable profile keys.
- Each `feature/gallery/resource-packs/<cameraKey>/` folder becomes one ZIP with fixed contents and no manifest: AI has `reference.png` and `prompt.md`; sticker has only `background.jpg`.
- The mock source opens `camera-packs/<cameraKey>.zip` for the selected camera. A future network source resolves the same key.
- Unlock installs that camera's package and only then persists the unlocked state. Startup does not download all packages; apply remains separate.
- The AI image request uses the segmented subject cutout followed by the selected example image; local sticker rendering continues to use only its background.

## Global Constraints

- Add exactly three fixed-prompt AI presets and three fixed-background local sticker presets.
- No text-model request is made at camera creation or capture time; AI capture continues to use the configured image model and explicit consent.
- Sticker output uses the actual captured bitmap dimensions; use aspect-preserving `AssetFit.COVER`, never stretch the person or hardcode preview dimensions.
- New presets start locked and unapplied; the existing native, cutout, nine-grid, and GIF states stay unchanged.
- The v6-to-v7 development migration deletes custom camera profiles and their camera assets, unlinks their camera-profile IDs from work history, and preserves media, photo sets, and completed works.
- Keep each camera's resources under `feature/gallery/resource-packs/<cameraKey>/`; do not add a combined package or shared manifest.
- Keep Debug-only network permissions and Release privacy checks unchanged.

## Review Focus

- A migrated v6 database contains custom profiles and assets: remove those rows, but retain photo sets, media, and work snapshots; verify in Task 1.
- A new database and a migrated database expose the same ten built-in profiles and initial lock state; verify both camera queries in Task 1.
- Missing/corrupt bundled JPEG files must not create a successful sticker camera whose background later fails to load; test installer and resource decoding in Task 1.
- Captured photos with different dimensions/aspect ratios must produce sticker outputs of exactly those dimensions, with no uncovered background edges; test in Task 4.
- AI presets must use the resource-pack prompt with the cutout and selected example image, and must still fail visibly if image service or consent is unavailable; verify in Task 2.

---

### Task 1: Seed the Built-In Catalog and Install Camera Resource Packs

**Files:**
- Modify: `docs/database/schema.sql`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt`
- Modify: `docs/database/verify_migrations.py`
- Modify: `core/model/src/main/kotlin/com/luma/core/model/camera/BuiltInCameraKey.kt`
- Modify: `feature/gallery/build.gradle.kts`
- Modify: `feature/gallery/src/test/kotlin/com/luma/feature/gallery/StickerBackgroundResourcesTest.kt`
- Modify: `app/build.gradle.kts` to enable Android-resource unit tests and add JUnit/Robolectric test dependencies
- Move/Create: camera-keyed source folders under `feature/gallery/resource-packs/` with fixed package filenames
- Create: `app/src/main/kotlin/com/luma/app/CameraResourcePackInstaller.kt`
- Test: `app/src/test/kotlin/com/luma/app/CameraResourcePackInstallerTest.kt`

**Interfaces:**
- Add `BuiltInCameraKey.AI_SUMMER_CARTOON`, `AI_SAKURA_CITY`, `AI_TROPICAL_ISLAND`, `STICKER_SUMMER_SKY`, `STICKER_SAKURA_CITY`, and `STICKER_TROPICAL_ISLAND`, with stable values matching their kebab-case names.
- Seed camera profile IDs `6..11` in that order. AI profiles use `CameraKind.AI`, `AI_CREATIVE`, empty nodes, and a `referenceImageAssetId`; their prompts come from `ai_reference` manifest entries. Sticker profiles use `CameraKind.AI`, `LOCAL_STICKER`, and a workflow containing the matching background `AssetNode`, `SubjectNode`, and person-over-background `BlendNode`.
- Seed resource IDs `1001..1006`: three sticker backgrounds attached to profile IDs `9..11`, and three AI references attached to profile IDs `6..8`. Store all six under `assets/` with their manifest dimensions and `adapter_key = resource_pack`.
- Add a mock `CameraResourcePackSource.open(cameraKey)` and `CameraResourcePackInstaller.install(cameraKey)`; validate the exact entry set, asset type, prompt, and dimensions before copying files to app-private storage.

- [ ] **Step 1: Extend migration verification for the built-in catalog**

  Update `verify_migrations.py` to assert that a fresh schema and a migrated database each contain the ten built-in profiles; new profiles are locked and unapplied; AI configs reference the correct resource IDs and contain no prompt text; and sticker configs reference their background IDs.

  Add a v6 fixture case with a user-created profile, attached `camera_asset`, a work referencing that profile, and a photo set. Assert that migration removes the profile and asset rows, nulls the work's camera reference, and retains the work, media assets, and photo set.

- [ ] **Step 2: Run migration verification and confirm the new assertions fail**

  Run: `python3 docs/database/verify_migrations.py`

  Expected: it fails because the fresh schema/migration does not yet contain the complete resource-pack catalog and v8 references.

- [ ] **Step 3: Add the database v7 seed and migration**

  Set `Migrations.CURRENT_VERSION` and `PRAGMA user_version` to `8`. Keep the v6-to-v7 catalog migration, then add a v7-to-v8 step that permits `asset_kind = 3`, converts AI configs to reference IDs, and inserts the three AI reference records. Preserve existing sticker assets, media, and photo-set rows.

  Keep the existing built-in profiles' unlock/applied state unchanged. Set the six new profiles to `is_unlocked = 0` and `is_enabled = 0`.

- [ ] **Step 4: Add failing tests for the supplied Android background resources**

  Update `StickerBackgroundResourcesTest` to open the ZIP package, assert AI/sticker resource separation, decode the three backgrounds and verify their source dimensions.

  Add `CameraResourcePackInstallerTest` using an isolated app-private `LumaFileStore`; assert one selected package installs at a time, fixed filenames match the camera kind, AI prompts load from their sidecars, and legacy manifest packages are rejected.

- [ ] **Step 5: Run the targeted resource tests and confirm they fail**

  Run: `./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*' :app:testDebugUnitTest --tests '*CameraResourcePackInstallerTest*'`

  Expected: assertions fail because per-camera ZIPs and the keyed installer are not yet implemented.

- [ ] **Step 6: Package the three supplied backgrounds and implement the installer**

  Put each camera's files in its own source folder. Use a Gradle task to stage one ZIP per camera as Android assets. Implement the keyed mock source and installer; do not install packages at application startup.

- [ ] **Step 7: Verify catalog, migration, and resource tests**

  Run:

  ```bash
  python3 docs/database/verify_migrations.py
  ./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*' :app:testDebugUnitTest --tests '*CameraResourcePackInstallerTest*'
  ```

  Expected: fresh and migrated databases have identical preset rows and camera query results; each camera ZIP installs only its own files at the paths referenced by AI and sticker workflows.

### Task 2: Remove Text-Model Camera Creation, Retain Image-Model Capture

**Files:**
- Modify: `app/src/main/kotlin/com/luma/app/LumaApplication.kt`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/kotlin/com/luma/app/LumaNavHost.kt`
- Modify: `app/src/main/kotlin/com/luma/app/LibraryNavHost.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/di/LumaGraph.kt`
- Modify: `docs/database/verify_migrations.py`
- Modify: `core/creation/build.gradle.kts`
- Modify: `gradle/libs.versions.toml`
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/prompt/Prompts.kt`
- Modify: `core/creation/src/test/kotlin/com/luma/core/creation/prompt/PromptFilesTest.kt`
- Modify: `core/creation/src/test/kotlin/com/luma/core/creation/provider/OpenAiCompatibleClientsTest.kt` to retain image-client tests
- Modify: `core/creation/src/main/assets/prompts/README.md`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/CameraScreen.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/CamerasScreen.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/CamerasViewModel.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/set/PhotoSetScreen.kt`
- Modify: `core/ui/src/main/kotlin/com/luma/core/ui/camera/ArcCameraSelector.kt`
- Modify: `core/ui/src/main/kotlin/com/luma/core/ui/camera/CameraCover.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/repository/CameraRepository.kt`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/dao/CameraProfileDao.kt`
- Modify: `core/ui/src/main/res/values/strings.xml`
- Modify: `core/ui/src/main/res/values-zh/strings.xml`
- Modify: `feature/camera/src/main/res/values/strings.xml`
- Modify: `feature/camera/src/main/res/values-zh/strings.xml`
- Modify: `feature/gallery/src/main/res/values/strings.xml`
- Modify: `feature/gallery/src/main/res/values-zh/strings.xml`
- Modify: `feature/settings/src/main/kotlin/com/luma/feature/settings/ProfileScreen.kt`
- Modify: `feature/settings/src/main/res/values/strings.xml`
- Modify: `feature/settings/src/main/res/values-zh/strings.xml`
- Delete: `core/data/src/main/kotlin/com/luma/core/data/creation/CameraCreation.kt`
- Delete: `core/data/src/main/kotlin/com/luma/core/data/repository/CameraCreationRepository.kt`
- Delete: `core/data/src/test/kotlin/com/luma/core/data/repository/CameraCreationRulesTest.kt`
- Delete: `feature/camera/src/main/kotlin/com/luma/feature/camera/create/CreateAiCameraScreen.kt`
- Delete: `feature/camera/src/main/kotlin/com/luma/feature/camera/create/CreateCameraViewModel.kt`
- Delete: `feature/camera/src/main/kotlin/com/luma/feature/camera/create/CreateReducer.kt`
- Delete: `feature/camera/src/test/kotlin/com/luma/feature/camera/create/CreateReducerTest.kt`
- Delete: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/CameraCreationChoiceScreen.kt`
- Delete: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/CreateCameraScreen.kt`
- Delete: `core/database/src/main/kotlin/com/luma/core/database/dao/CameraDeleteSql.kt`
- Delete: `core/model/src/main/kotlin/com/luma/core/model/camera/CameraDeletion.kt`
- Delete: `core/model/src/test/kotlin/com/luma/core/model/camera/CameraDeletionTest.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CameraArchitect.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CameraDesign.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CreationEvent.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CreationRequest.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CreationText.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/remote/ConsentAwareCameraArchitect.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/remote/RemoteCameraArchitect.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/remote/ReferenceImageDataSource.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/provider/TextModelClient.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/provider/OpenAiCompatibleChatClient.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/sample/SamplePortrait.kt`
- Delete: `core/creation/src/main/assets/prompts/camera_architect/system.v1.md`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/remote/RemoteCameraArchitectTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/remote/ConsentAwareCameraArchitectTest.kt`
- Retain image-model and legacy renderer tests.

**Interfaces:**
- Remove `LumaGraph.creation` and its `CameraCreation` dependency.
- Remove all camera-creation routes, add-camera dial slots/cards, and custom-camera deletion; retain the shared built-in catalog surfaces and unlock/apply/order behavior.
- Keep `ImageModelClient`, `InlineReferenceImageClient`, `RemoteWorkflowImageRenderer`, and `WorkflowCaptureRenderer` for preset AI capture.
- Define AI availability from the image endpoint alone. `LumaApplication` must not construct a text client or architect.
- Remove `AI_TEXT_*`, `luma.ai.text*`, and OpenAI Kotlin chat-client wiring; retain image endpoint properties and image-model capture consent.
- `CameraScreen` gates AI capture on image configuration and saved consent; first-use consent confirmation does not capture automatically. `ProfileScreen(graph: LumaGraph)` exposes the persistent enable/revoke switch.

- [ ] **Step 1: Confirm the fixed-prompt image-renderer contract**

  Keep `RemoteWorkflowImageRendererTest.aiCreativeSendsTheCutoutAndItsExampleImageInsteadOfTheOriginalPhoto` as the contract test: the image request uses the resource-pack prompt and contains the transparent cutout followed by the selected example image.

- [ ] **Step 2: Run the focused renderer test**

  Run: `./gradlew :core:data:testDebugUnitTest --tests '*RemoteWorkflowImageRendererTest*'`

- [ ] **Step 3: Remove user camera creation end-to-end**

  Remove the camera architect, request/event/design models, `CameraCreation`, `CameraCreationRepository`, text client implementation, and OpenAI Kotlin dependency. Remove text-model BuildConfig fields and runtime properties. In the same task, remove camera-creation routes/screens, add-camera dial/manager entries, and custom-camera deletion so no feature still depends on `LumaGraph.creation`. Update `verify_migrations.py` to test only the built-in catalog and v6 cleanup, not runtime custom-camera CRUD. Move AI consent out of the removed creator: gate AI shutter capture with the persisted opt-in and add the Profile switch. Keep fixed prompts routed to the image model.

- [ ] **Step 4: Verify image-only capture and compile remaining providers**

  Run: `python3 docs/database/verify_migrations.py && ./gradlew :core:creation:testDebugUnitTest :core:data:testDebugUnitTest :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest :app:testDebugUnitTest :feature:settings:compileDebugKotlin :app:compileDebugKotlin`

  Expected: text-model code has no application call path; image-model preset rendering and legacy workflow rendering still pass.

### Task 3: Localize and Validate Built-In Camera Catalog Behavior

**Files:**
- Modify: `core/ui/src/main/kotlin/com/luma/core/ui/LocalizedText.kt`
- Modify: `core/model/src/main/kotlin/com/luma/core/model/camera/RecreateRules.kt`
- Modify: `core/model/src/test/kotlin/com/luma/core/model/camera/RecreateRulesTest.kt`
- Modify: `core/ui/src/main/res/values/strings.xml`
- Modify: `core/ui/src/main/res/values-zh/strings.xml`
- Modify: `feature/camera/src/main/res/values/strings.xml`
- Modify: `feature/camera/src/main/res/values-zh/strings.xml`

**Interfaces:**
- `PhotoSetScreen` recreates works only with compatible built-in cameras; when no built-in camera is compatible, hide the dial rather than showing a creation affordance.
- `RecreateRules.canRecreate` allows built-in `AI_CREATIVE` and `LOCAL_STICKER` profiles for image sources, and rejects unsupported media kinds.

- [ ] **Step 1: Add failing recreate-rule coverage for built-in presets**

  Extend `RecreateRulesTest` to assert that a built-in `AI_CREATIVE` and `LOCAL_STICKER` camera can recreate an image, while the same cameras cannot recreate a GIF or video.

- [ ] **Step 2: Run the focused rule tests and confirm the new built-in cases fail**

  Run: `./gradlew :core:model:test --tests '*RecreateRulesTest*'`

  Expected: the current rule only permits AI recreation for user-created cameras.

- [ ] **Step 3: Apply the built-in recreation rules**

  Implement the image-source-only behavior in `RecreateRules.canRecreate`; make PhotoSet dial handling safely hide itself when no built-in camera is compatible.

- [ ] **Step 4: Localize the six preset names and descriptions**

  Add English and Chinese names/descriptions for the six new `BuiltInCameraKey` values in `core:ui`. Ensure the covers distinguish AI from local sticker cameras and remove "New camera" fallback text.

- [ ] **Step 5: Run camera, Gallery, and recreation tests**

  Run: `./gradlew :core:model:test :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest :app:compileDebugKotlin`

  Expected: no user-creation route or affordance remains, all built-in profiles compile through both camera surfaces, and recreation eligibility is correct.

### Task 4: Verify Variable-Aspect Sticker Rendering and Remove User-Asset Creation

**Files:**
- Modify: `core/data/src/main/kotlin/com/luma/core/data/repository/AssetManager.kt`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/dao/CameraAssetDao.kt`
- Modify: `core/image/src/test/kotlin/com/luma/core/image/workflow/WorkflowEngineTest.kt`
- Modify: `feature/gallery/src/test/kotlin/com/luma/feature/gallery/StickerBackgroundResourcesTest.kt`
- Delete: `core/data/src/main/kotlin/com/luma/core/data/repository/LocalStickerAssetImporter.kt`
- Delete: `core/data/src/test/kotlin/com/luma/core/data/repository/StickerAssetImportTest.kt`
- Delete: `core/image/src/main/kotlin/com/luma/core/image/TransparentStickerValidator.kt`
- Delete: `core/image/src/test/kotlin/com/luma/core/image/TransparentStickerValidatorTest.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/AssetSpec.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/AssetStore.kt`
- Delete: `feature/gallery/src/main/res/drawable/sticker_background_beach.xml`
- Delete: `feature/gallery/src/main/res/drawable/sticker_background_ocean.xml`
- Delete: `feature/gallery/src/main/res/drawable/sticker_background_lake.xml`
- Delete: `feature/gallery/src/main/res/drawable/sticker_background_mountain.xml`
- Delete: `feature/gallery/src/main/res/drawable/sticker_overlay_petals.xml`
- Delete: `feature/gallery/src/main/res/drawable/sticker_overlay_sparkles.xml`

**Interfaces:**
- Remove arbitrary draft/list/save APIs used only by camera creation. Keep `AssetManager.load/file/knownPaths` and `cleanUnused` for bundled/legacy workflow assets and orphan cleanup.
- Preserve `WorkflowEngine.render(photo, workflow)` output dimensions exactly equal to `photo.width × photo.height`.

- [ ] **Step 1: Extend sticker rendering coverage to real preset dimensions**

  Extend the existing workflow rendering/resource tests with captured sizes `1280×1792` and `1080×1440` using background assets of different portrait ratios. Assert the sticker output matches the source dimensions, the background reaches all four corners, and the subject remains undistorted.

- [ ] **Step 2: Run the targeted image and resource tests**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*WorkflowEngineTest*' :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*'`

- [ ] **Step 3: Keep preset backgrounds proportional and remove user-only asset paths**

  Keep the sticker workflow's background node on `AssetFit.COVER`. The background is fit to the actual captured bitmap, not the viewfinder's preview size. Change production fit code only if the new resource-based test exposes a real uncovered edge. Remove gallery sticker/background importing, transparency validation, and draft-asset APIs no longer used by built-in presets.

### Task 5: Verify the Pre-Launch Catalog End to End

**Files:**
- Modify: `README.md`
- Modify: `docs/database/database-design.md`
- Verify: `docs/database/schema.sql`
- Verify: `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt`
- Verify: `app/src/main/kotlin/com/luma/app/LumaApplication.kt`
- Verify: `core/data/src/main/kotlin/com/luma/core/data/processor/WorkProcessor.kt`

**Interfaces:**
- Fresh and v6-upgraded databases expose the same ten built-in profiles.
- AI profiles route the cutout and selected resource-pack example/prompt to the remote image model only after consent; local sticker profiles route to the local workflow engine and never require the image endpoint.
- Sticker outputs preserve the captured bitmap's dimensions; AI requests use the captured dimensions and the reference-matched prompt. Originals remain in the photo set.

- [ ] **Step 1: Update product, privacy, and database documentation**

  Remove text-model camera creation, arbitrary user camera creation, and generated/draft sticker asset descriptions. Document the three AI reference presets, three local sticker backgrounds, image-model consent, resource-package source, and schema v9 catalog.

- [ ] **Step 2: Run all targeted module tests and migration verification**

  Run:

  ```bash
  ./gradlew :core:workflow:test :core:image:testDebugUnitTest :core:creation:testDebugUnitTest :core:data:testDebugUnitTest :core:model:test :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest :app:testDebugUnitTest
  python3 docs/database/verify_migrations.py
  ```

- [ ] **Step 3: Build Debug and verify privacy manifests**

  Run: `./gradlew :app:assembleDebug :app:verifyDebugPrivacy :app:verifyReleasePrivacy`

  Expected: Debug includes only the image-model network path, Release has no network permission or model secrets, and local sticker processing works without network.

- [ ] **Step 4: Run final repository checks**

  Run: `git diff --check && git status --short`

  Expected: only the catalog redesign, packaged resources, directly related docs, and tests are changed.
