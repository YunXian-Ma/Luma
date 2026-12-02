# Per-Camera Resource Packages

## Intent

Each camera must be independently downloadable and installable. A shared package containing all cameras makes a one-camera download impossible and requires maintaining a central `manifest.json`; this design removes both constraints.

## Goals

- One ZIP package per built-in camera, with no manifest inside the ZIP and no shared catalog manifest.
- AI camera packages contain exactly `reference.png` and `prompt.txt`.
- Sticker camera packages contain only `background.jpg`.
- Download and install only the selected camera package; the APK-backed mock source must use the same per-camera boundary as a future network source.
- A camera becomes unlocked only after its package installs successfully. Applying it remains a separate user action.

## Non-goals

- User-created cameras or arbitrary downloadable assets.
- Downloading all camera resources during application startup.
- Backward compatibility with the earlier combined `default-v1` package; this is pre-launch.

## Anti-goals

- Do not add a global manifest or require editing one file to register every camera.
- Do not mark a camera unlocked when its package is missing or fails to install.
- Do not put AI prompts in sticker packages or backgrounds in AI packages.

## Approaches

1. **One combined ZIP plus `manifest.json` (current implementation):** easy to validate as a whole, but every camera is coupled to one download and one central manifest. Rejected because it conflicts with independent camera downloads.
2. **One ZIP per camera with fixed filenames (selected):** the camera key selects the package; the package type and expected file names come from the camera profile and its `camera_asset` metadata. This gives one atomic download/install per camera without a package manifest.
3. **Download each package file separately:** no ZIP, but AI cameras require at least two coordinated downloads and can be left partially installed. Rejected in favor of one camera/one archive.

## Design

- Source folders are keyed by camera, for example:

  ```text
  feature/gallery/resource-packs/
    ai-summer-cartoon/reference.png
    ai-summer-cartoon/prompt.txt
    sticker-summer-sky/background.jpg
  ```

- Gradle creates one APK asset ZIP per source folder, named by `cameraKey`. The mock source exposes `open(cameraKey)` and reads only that camera's archive. A future network source can resolve the same key to a URL or server-side version; no shared manifest is needed.
- The installer receives one camera key, validates that the archive contains exactly the expected entries for its `AssetKind`, decodes the image against database dimensions, and installs the image and optional prompt into app-private storage.
- Unlock triggers installation for that camera. The unlock state changes only after installation succeeds; failures remain visible and leave the camera locked. Applying remains independent.
- Startup reads already-installed local package data needed by rendering but does not fetch or install every package.
- AI rendering uses the installed prompt and reference image with the segmented person cutout. Sticker rendering uses only its installed background.

## Validation

- Each archive contains only its fixed, type-specific files and no `manifest.json`.
- Tests cover per-key lookup, isolated installation, image dimensions, prompt/background separation, and unlock failure behavior.
- Build and migration checks confirm camera asset IDs and paths still match the per-camera package contents.
