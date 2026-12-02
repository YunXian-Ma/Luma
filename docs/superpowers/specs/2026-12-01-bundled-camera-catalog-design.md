# Bundled Camera Catalog Design

> Resource packaging in this earlier catalog design is superseded by [Per-Camera Resource Packages](./2026-12-02-per-camera-resource-packs-design.md): each camera now has its own manifest-free ZIP, downloaded only when that camera is unlocked.

## Intent

Replace user-created camera flows with a curated, bundled camera catalog. The catalog is designed by the app: users unlock and apply cameras, but cannot create prompts, choose arbitrary material, or save custom camera profiles.

Text-model camera creation is removed. AI cameras segment the person on-device, then send the transparent cutout, selected example image, and its resource-pack prompt to the configured image model. Sticker cameras remain fully local and composite a resource-pack background behind an on-device person cutout.

The test device showed that the captured source and local sticker output are both 1280×1792. The render pipeline already sizes the person and output to the captured bitmap; backgrounds must be aspect-preserving `COVER` fits into that actual canvas, not resized to a fixed preview size.

## Goals

- Keep the existing native, cutout, nine-grid, and GIF cameras.
- Add three unlockable AI presets with fixed prompts:
  - Neon city
  - Dark fantasy
  - Voxel world
- Add three unlockable local sticker presets using the corresponding user-supplied background images.
- Use one shared database-backed built-in profile catalog for the camera dial and the Gallery Cameras tab. Preset profile records, unlock state, applied state, and order must be visible through the existing `CameraRepository` flows.
- Store only an AI reference asset ID in the preset workflow configuration. Load `reference.png` and `prompt.md` from that camera's ZIP; no text-model call is made at camera creation or capture time.
- Keep sticker capture on device: segment the person from the captured bitmap, fit the chosen background to that bitmap's dimensions, composite without distortion, and retain the original photo.
- Keep each camera's resources independent: an AI ZIP contains its example and prompt, while a sticker ZIP contains only its background.
- Install only the requested camera ZIP into app-private storage; use an APK-backed mock source now and retain a source interface for a future network download implementation.

## Non-goals

- User-created cameras, camera creation screens, prompt editing, arbitrary workflow editing, user-selected backgrounds, or runtime asset imports.
- Text-model configuration or requests.
- AI preview images, AI-generated stickers, AI-generated GIFs, or local/demonstration fallbacks for failed AI image generation.
- Automatically exporting every capture to the Android system photo gallery. Captures remain in Luma's photo sets; explicit "Save to photos" behavior remains unchanged.
- Supporting a released pre-catalog app version. This is a pre-launch product change.

## Anti-goals

- Do not silently turn a failed AI capture into a local sticker result.
- Do not stretch either the captured person or the background to a different aspect ratio.
- Do not delete photo sets, originals, or generated works when removing the development-only custom-camera feature.

## Approaches

### A. Seed the existing camera-profile database (selected)

Represent all six new presets as built-in `camera_profile` rows. The existing camera manager remains the single source for ordering, applying, unlocking, and showing cameras in both the dial and Gallery. Keep each camera's materials and prompt in its own ZIP; install only the selected camera package into app-private storage for the workflow engine and AI renderer.

This reuses the database and rendering contracts already used by the app. It requires a schema/data version bump and an idempotent packaged-asset installer.

### B. Hardcode a separate camera catalog in Kotlin

Define presets in a Kotlin list and persist only unlock state. This avoids profile seeding, but splits the camera list from the existing database-backed management and work snapshots. That duplicates ordering and applied-state behavior and makes it easier for the dial and Gallery list to disagree.

### Decision

Use approach A for camera profiles and package metadata. The existing app already uses `camera_profile` as the shared catalog, and the requested unlock behavior is persisted there. Keep downloadable content in per-camera ZIPs instead of embedding individual image resources or prompts in Kotlin/database configuration.

## Product behavior

- The camera dial contains only applied, unlocked built-in cameras.
- The Gallery Cameras tab lists all built-in cameras, including locked presets, with the current unlock and apply controls.
- The three supplied sticker backgrounds each map to a separate camera profile and a fixed local workflow. There is no background picker in the app.
- Each AI preset references a matching example image and fixed prompt in its camera ZIP. The model receives the cutout first and example second; the prompt preserves identity and directs generation to match the reference composition.
- The first use of an AI camera shows an explicit consent dialog before capture; accepting persists the existing online-AI consent. The Profile ("My") page provides a switch to revoke that consent at any time.
- Online-AI consent covers the on-device cutout and selected camera-package example/prompt sent to the image model. Missing image-model configuration, missing consent, or model failure is surfaced as an error.
- The four existing built-in cameras retain their current initial state. The six new presets are proposed to start locked and not applied; this is a builder choice for approval, not a previously specified pricing decision.
- The v6-to-v7 development migration deletes `profile_origin = 1` camera profiles and their `camera_asset` rows/files, and nulls `creative_work.camera_profile_id` for those profiles. Existing photo sets, source media, completed works, and their camera snapshots remain.

## Data and resource design

- Keep `docs/database/schema.sql` and `Migrations.kt` aligned at schema v9. The v6-to-v7 migration removes the unshipped user-camera records/assets while preserving photo and work history; v7-to-v8 adds AI reference assets and updates existing AI work snapshots; v8-to-v9 aligns AI display labels with their reference images while preserving stable profile keys.
- Seed six stable built-in keys, three `AI_CREATIVE` and three `LOCAL_STICKER`, using the existing workflow JSON format. The custom camera flow and its `profile_origin = 1` creation paths are removed.
- Register each camera asset against its profile. The installer selects one ZIP by `cameraKey`, checks that its fixed filenames match the database asset type and dimensions, then copies the image into app-private storage for the `AssetManager` and `WorkflowEngine`.
- Store one source folder per camera under `feature/gallery/resource-packs/<cameraKey>/`; Gradle packages each folder as `camera-packs/<cameraKey>.zip`. The mock source opens only the requested camera ZIP; a future network source can resolve the same key without a shared manifest.
- Remove the previous hand-authored landscape backgrounds if they are no longer referenced; retain only bundled overlay assets that are actually assigned to a preset.
- Use `AssetFit.COVER` to crop backgrounds proportionally to the current captured bitmap. Do not apply a preview-derived fixed width/height.

## Runtime and privacy

- `LumaApplication.remoteAiAvailable` is based on image-model configuration only.
- Remove text-model endpoint properties and app wiring for `TextModelClient` / camera architect requests. Keep only the image-model client path needed for AI captures.
- Remove the creation entry route from the camera home and Gallery camera manager. Remove the user camera builder and custom-camera deletion UI.
- Persist AI consent and require it before each AI capture is processed. The capture flow requests opt-in on first use; the Profile page can revoke it. Local sticker cameras do not require consent or network access.

## Validation

- Add a regression test that renders bundled sticker backgrounds over multiple captured canvas aspect ratios and asserts the result exactly matches the source dimensions without transparent side bands.
- Test that each built-in workflow references an available package asset; AI ZIPs contain a reference and prompt while sticker ZIPs contain only a background.
- Test that a single camera ZIP is installed and validated, including type separation, image dimensions, prompt lookup, and rejection of the old manifest format.
- Verify new installs and a development database at the current schema version receive the same preset catalog and correct initial lock state.
- Verify the Gallery Cameras list and camera dial observe the same seeded profiles.
- Run workflow, image, data, camera, gallery, migration, Debug build, and privacy-manifest checks.
