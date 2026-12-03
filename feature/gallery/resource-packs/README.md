# Camera resource packs

Each immediate child directory is one camera, named by its `profile_key`. Adding a camera needs **no Kotlin
change**: add a directory here and its database rows.

## Directory contents

| Camera type | Files |
| - | - |
| AI template camera | `reference.png` (the template image), `prompt.md` (scene prompt), `cover.jpg` |
| Sticker camera | `background.jpg`, `cover.jpg` |
| Built-in capture mode (native, cutout, nine-grid, gif) | `cover.jpg` only; no ZIP is built |

- `cover.jpg` (about 360 px wide) is published separately as `camera-covers/<key>.jpg` so the catalog can show
  it before the pack is downloaded. All other files are zipped into `camera-packs/<key>.zip`.
- AI `prompt.md` only describes this template: which character to replace, what stays fixed, and any
  exceptions (for example "use the user's own hairstyle"). The shared identity and blending rules live in
  `core/creation/src/main/assets/prompts/ai_camera/template_swap.v1.md`; the model receives image 1 = the
  user's face crop and image 2 = `reference.png`. Output keeps the template's aspect ratio.

## Database rows (in `docs/database/schema.sql` and a new `Migrations.kt` step)

1. `camera_profile`: `profile_key` = directory name, `camera_kind = 2`, `config_json` with
   `"mode":"AI_CREATIVE","referenceImageAssetId":<asset id>` (AI) or the `LOCAL_STICKER` node graph (sticker),
   `preview_ref = 'file:///android_asset/camera-covers/<key>.jpg'`, `labels_json` with `zh`/`en` names and
   descriptions, `is_enabled = 0`, `is_unlocked = 0`.
   For an animated camera add `"sprite":{"rows":3,"columns":3,"frameMs":140}` to the workflow: the model
   draws that grid (the shared `ai_camera/sprite_sheet.v1.md` rules are appended automatically) and the
   result is sliced into frames and saved as a looping GIF. Use a grid template as `reference.png`.
2. `camera_asset`: `asset_kind = 3` (AI template) or `0` (background), `adapter_key = 'resource_pack'`,
   the app-private `storage_path`, and the image's exact `width`/`height` (the installer verifies them).

Run `./gradlew :feature:gallery:packageCameraResourcePacks` to build the archives. Unlocking a camera installs
only its pack; packs of unlocked cameras are re-installed on app start so updated templates and prompts apply.
