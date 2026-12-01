# Bundled Camera Catalog Design

## Intent

Replace user-created camera flows with a curated, bundled camera catalog. The catalog is designed by the app: users unlock and apply cameras, but cannot create prompts, choose arbitrary material, or save custom camera profiles.

Text-model camera creation is removed. AI cameras continue to send a captured photo and their bundled fixed prompt to the configured image model at capture time. Sticker cameras remain fully local and replace the captured background with a bundled scene behind an on-device person cutout.

The test device showed that the captured source and local sticker output are both 1280×1792. The render pipeline already sizes the person and output to the captured bitmap; backgrounds must be aspect-preserving `COVER` fits into that actual canvas, not resized to a fixed preview size.

## Goals

- Keep the existing native, cutout, nine-grid, and GIF cameras.
- Add three unlockable AI presets with fixed prompts:
  - Summer cartoon
  - Spring sakura city
  - Tropical island
- Add three unlockable local sticker presets using the corresponding user-supplied background images.
- Use one shared database-backed built-in profile catalog for the camera dial and the Gallery Cameras tab. Preset profile records, unlock state, applied state, and order must be visible through the existing `CameraRepository` flows.
- Store AI prompts in the preset workflow configuration. Each AI capture uses the image model directly; no text-model call is made at camera creation or capture time.
- Keep sticker capture on device: segment the person from the captured bitmap, fit the chosen background to that bitmap's dimensions, composite without distortion, and retain the original photo.
- Rename and package the supplied files under valid Android resource names:
  - `sticker_background_summer_sky.jpg`
  - `sticker_background_sakura_city.jpg`
  - `sticker_background_tropical_island.jpg`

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

Represent all six new presets as built-in `camera_profile` rows. The existing camera manager remains the single source for ordering, applying, unlocking, and showing cameras in both the dial and Gallery. Sticker assets are bundled and installed into app-private asset storage, then referenced by the local workflow. AI prompt text is embedded in each preset's `AI_CREATIVE` workflow configuration.

This reuses the database and rendering contracts already used by the app. It requires a schema/data version bump and an idempotent packaged-asset installer.

### B. Hardcode a separate camera catalog in Kotlin

Define presets in a Kotlin list and persist only unlock state. This avoids profile seeding, but splits the camera list from the existing database-backed management and work snapshots. That duplicates ordering and applied-state behavior and makes it easier for the dial and Gallery list to disagree.

### Decision

Use approach A. The existing app already uses `camera_profile` as the shared catalog, and the requested unlock behavior is persisted there.

## Product behavior

- The camera dial contains only applied, unlocked built-in cameras.
- The Gallery Cameras tab lists all built-in cameras, including locked presets, with the current unlock and apply controls.
- The three supplied sticker backgrounds each map to a separate camera profile and a fixed local workflow. There is no background picker in the app.
- Each AI preset has a fixed, original generation prompt matched to its theme. The prompt must preserve the captured subject's identity, face, body shape, pose, and clothing; fill the full captured frame; and preserve its aspect ratio.
- The first use of an AI camera shows an explicit consent dialog before capture; accepting persists the existing online-AI consent. The Profile ("My") page provides a switch to revoke that consent at any time.
- Online-AI consent applies only to the captured photo sent to the image model with the selected preset's fixed prompt. Missing image-model configuration, missing consent, or model failure is surfaced as an error.
- The four existing built-in cameras retain their current initial state. The six new presets are proposed to start locked and not applied; this is a builder choice for approval, not a previously specified pricing decision.
- The v6-to-v7 development migration deletes `profile_origin = 1` camera profiles and their `camera_asset` rows/files, and nulls `creative_work.camera_profile_id` for those profiles. Existing photo sets, source media, completed works, and their camera snapshots remain.

## Data and resource design

- Bump the database catalog version and keep `docs/database/schema.sql` and `Migrations.kt` aligned. The v6-to-v7 migration removes the unshipped user-camera records/assets while preserving photo and work history; it then seeds the same built-in profile catalog as a fresh install.
- Seed six stable built-in keys, three `AI_CREATIVE` and three `LOCAL_STICKER`, using the existing workflow JSON format. The custom camera flow and its `profile_origin = 1` creation paths are removed.
- Register bundled background assets against their sticker camera profiles. The installer must be idempotent and copy bundled data to app-private asset storage, where the existing `AssetManager` and `WorkflowEngine` can load it.
- Put the supplied JPEGs in `feature/gallery/src/main/res/drawable-nodpi/` with lowercase ASCII names. `res/background/` is not a valid Android resource directory.
- Remove the previous hand-authored landscape backgrounds if they are no longer referenced; retain only bundled overlay assets that are actually assigned to a preset.
- Use `AssetFit.COVER` to crop backgrounds proportionally to the current captured bitmap. Do not apply a preview-derived fixed width/height.

## Runtime and privacy

- `LumaApplication.remoteAiAvailable` is based on image-model configuration only.
- Remove text-model endpoint properties and app wiring for `TextModelClient` / camera architect requests. Keep only the image-model client path needed for AI captures.
- Remove the creation entry route from the camera home and Gallery camera manager. Remove the user camera builder and custom-camera deletion UI.
- Persist AI consent and require it before each AI capture is processed. The capture flow requests opt-in on first use; the Profile page can revoke it. Local sticker cameras do not require consent or network access.

## Validation

- Add a regression test that renders bundled sticker backgrounds over multiple captured canvas aspect ratios and asserts the result exactly matches the source dimensions without transparent side bands.
- Test that each built-in workflow references an available bundled asset and that fixed AI presets carry a non-blank prompt.
- Verify new installs and a development database at the current schema version receive the same preset catalog and correct initial lock state.
- Verify the Gallery Cameras list and camera dial observe the same seeded profiles.
- Run workflow, image, data, camera, gallery, migration, Debug build, and privacy-manifest checks.
