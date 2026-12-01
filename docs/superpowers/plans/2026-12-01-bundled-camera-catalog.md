# Bundled Camera Catalog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace user-created cameras with a database-backed catalog of built-in AI and local sticker camera presets.

**Architecture:** Keep `camera_profile` as the single source for the dial, Gallery Cameras tab, unlock state, application state, and ordering. Seed three fixed-prompt `AI_CREATIVE` profiles and three `LOCAL_STICKER` profiles; install their bundled background files into app-private storage for the existing workflow engine. Remove the text-model camera architect and user-camera creation path while retaining the image-model capture renderer.

**Tech Stack:** Kotlin, AndroidX SQLite, Kotlin Serialization, Jetpack Compose, Android resources, ML Kit Selfie Segmentation, existing Ktor image-model adapter, JUnit/Robolectric.

**Spec:** [2026-12-01-bundled-camera-catalog-design.md](../specs/2026-12-01-bundled-camera-catalog-design.md)

## Global Constraints

- Add exactly three fixed-prompt AI presets and three fixed-background local sticker presets.
- No text-model request is made at camera creation or capture time; AI capture continues to use the configured image model and explicit consent.
- Sticker output uses the actual captured bitmap dimensions; use aspect-preserving `AssetFit.COVER`, never stretch the person or hardcode preview dimensions.
- New presets start locked and unapplied; the existing native, cutout, nine-grid, and GIF states stay unchanged.
- The v6-to-v7 development migration deletes custom camera profiles and their camera assets, unlinks their camera-profile IDs from work history, and preserves media, photo sets, and completed works.
- Package the supplied JPEGs under valid `drawable-nodpi` resource names: `sticker_background_summer_sky.jpg`, `sticker_background_sakura_city.jpg`, and `sticker_background_tropical_island.jpg`.
- Keep Debug-only network permissions and Release privacy checks unchanged.

## Review Focus

- A migrated v6 database contains custom profiles and assets: remove those rows, but retain photo sets, media, and work snapshots; verify in Task 1.
- A new database and a migrated database expose the same ten built-in profiles and initial lock state; verify both camera queries in Task 1.
- Missing/corrupt bundled JPEG files must not create a successful sticker camera whose background later fails to load; test installer and resource decoding in Task 1.
- Captured photos with different dimensions/aspect ratios must produce sticker outputs of exactly those dimensions, with no uncovered background edges; test in Task 4.
- AI presets must use their stored fixed prompts and only the captured photo, and must still fail visibly if image service or consent is unavailable; verify in Task 2.

---

### Task 1: Seed the Built-In Catalog and Install Background Assets

**Files:**
- Modify: `docs/database/schema.sql`
- Modify: `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt`
- Modify: `docs/database/verify_migrations.py`
- Modify: `core/model/src/main/kotlin/com/luma/core/model/camera/BuiltInCameraKey.kt`
- Modify: `feature/gallery/src/test/kotlin/com/luma/feature/gallery/StickerBackgroundResourcesTest.kt`
- Modify: `app/build.gradle.kts` to enable Android-resource unit tests and add JUnit/Robolectric test dependencies
- Create: `app/src/main/kotlin/com/luma/app/BundledCameraAssetInstaller.kt`
- Test: `app/src/test/kotlin/com/luma/app/BundledCameraAssetInstallerTest.kt`
- Move and rename:
  - `feature/gallery/src/main/res/background/【哲风壁纸】卡通插画-夏日-天空.jpg` to `feature/gallery/src/main/res/drawable-nodpi/sticker_background_summer_sky.jpg`
  - `feature/gallery/src/main/res/background/【哲风壁纸】城市建筑-春日-樱花.jpg` to `feature/gallery/src/main/res/drawable-nodpi/sticker_background_sakura_city.jpg`
  - `feature/gallery/src/main/res/background/【哲风壁纸】手机-椰树-海岛风光.jpg` to `feature/gallery/src/main/res/drawable-nodpi/sticker_background_tropical_island.jpg`

**Interfaces:**
- Add `BuiltInCameraKey.AI_SUMMER_CARTOON`, `AI_SAKURA_CITY`, `AI_TROPICAL_ISLAND`, `STICKER_SUMMER_SKY`, `STICKER_SAKURA_CITY`, and `STICKER_TROPICAL_ISLAND`, with stable values matching their kebab-case names.
- Seed camera profile IDs `6..11` in that order. AI profiles use `CameraKind.AI`, `AI_CREATIVE`, empty nodes, and a non-blank theme prompt. Sticker profiles use `CameraKind.AI`, `LOCAL_STICKER`, and a workflow containing the matching `AssetNode`, `SubjectNode`, and person-over-background `BlendNode`.
- Seed bundled background asset IDs `1001..1003`, attached to sticker profile IDs `9..11`, with storage paths `assets/sticker_background_<theme>.jpg` and dimensions matching the supplied files: `2160×4680`, `2160×4320`, and `2160×3845`.
- Add `BundledCameraAssetInstaller(context: Context, store: LumaFileStore).install()`; it copies each packaged resource to its exact app-private storage path when the target is missing or fails the expected-dimensions check, and leaves a valid installed file untouched.

- [ ] **Step 1: Extend migration verification for the built-in catalog**

  Update `verify_migrations.py` to assert that a fresh schema and a v6-to-v7 migrated database each contain the four existing built-ins plus the six new profile keys; the six new profiles are locked and unapplied; the AI configs parse with non-blank prompts; and sticker configs reference the three seeded asset IDs.

  Add a v6 fixture case with a user-created profile, attached `camera_asset`, a work referencing that profile, and a photo set. Assert that migration removes the profile and asset rows, nulls the work's camera reference, and retains the work, media assets, and photo set.

- [ ] **Step 2: Run migration verification and confirm the new assertions fail**

  Run: `python3 docs/database/verify_migrations.py`

  Expected: it fails because schema/migration version 6 has no new presets and does not clean up development-only custom cameras.

- [ ] **Step 3: Add the database v7 seed and migration**

  Set `Migrations.CURRENT_VERSION` and `PRAGMA user_version` to `7`. Seed profile IDs `6..11` and asset IDs `1001..1003` in `schema.sql`; add a `6L to listOf(...)` migration with the same rows. The migration must delete profile-origin-1 profiles and their asset rows, unlink `creative_work.camera_profile_id`, then insert the six new profiles and three asset records. Preserve all media and photo-set rows.

  Keep the existing built-in profiles' unlock/applied state unchanged. Set the six new profiles to `is_unlocked = 0` and `is_enabled = 0`.

- [ ] **Step 4: Add failing tests for the supplied Android background resources**

  Update `StickerBackgroundResourcesTest` to decode each renamed JPEG from `drawable-nodpi`, assert the expected source dimensions, and verify opaque pixels. Do not retain tests for the old hand-authored landscape backgrounds.

  Add `BundledCameraAssetInstallerTest` using Robolectric resources and an isolated app-private `LumaFileStore`; assert missing files are installed, valid files are unchanged on a second install, and a corrupt/wrong-size file is repaired from the packaged resource.

- [ ] **Step 5: Run the targeted resource tests and confirm they fail**

  Run: `./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*' :app:testDebugUnitTest --tests '*BundledCameraAssetInstallerTest*'`

  Expected: compilation or assertions fail because the resources have not been moved/renamed and the installer does not exist yet.

- [ ] **Step 6: Package the three supplied backgrounds and implement the installer**

  Move the JPEGs into `drawable-nodpi` with the exact resource names above. Implement the installer to copy each resource to its corresponding relative path in `StoreDir.ASSETS`; add it to application startup before the workflow worker can process captures. Keep the original media and other files untouched.

- [ ] **Step 7: Verify catalog, migration, and resource tests**

  Run:

  ```bash
  python3 docs/database/verify_migrations.py
  ./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*' :app:testDebugUnitTest --tests '*BundledCameraAssetInstallerTest*'
  ```

  Expected: fresh and migrated databases have identical preset rows and camera query results; all three resources are packaged and installed at the paths referenced by the sticker workflows.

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

  Keep `RemoteWorkflowImageRendererTest.aiCreativeUsesSavedPromptAndOnlyTheCapturedPhoto` as the contract test: the image request uses the preset's saved prompt and contains only the captured photo reference.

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
- AI profiles route to the remote image model only after consent; local sticker profiles route to the local workflow engine and never require the image endpoint.
- Sticker outputs preserve the captured bitmap's dimensions; AI requests use the captured dimensions and fixed prompt. Originals remain in the photo set.

- [ ] **Step 1: Update product, privacy, and database documentation**

  Remove text-model camera creation, arbitrary user camera creation, and generated/draft sticker asset descriptions. Document the three fixed-prompt AI presets, three local sticker backgrounds, image-model consent, and schema v7 catalog.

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
