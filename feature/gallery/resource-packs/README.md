# Camera resource packs

Each immediate child directory is one camera's package source, keyed by its `cameraKey`.

- AI camera folders contain `reference.png` and `prompt.txt`.
- Sticker camera folders contain only `background.jpg`.

Run `./gradlew :feature:gallery:packageCameraResourcePacks` to build one ZIP per camera. Android variants stage them as `camera-packs/<cameraKey>.zip` assets. The mock source opens only the requested camera ZIP; a network-backed source can later resolve the same camera key without a shared manifest.

The app validates each package against the camera's database asset type and dimensions before copying it to app-private storage. The manager downloads a package when the user unlocks that camera; failed downloads leave it locked, and applying it remains separate. Startup does not download all packages. Keep the camera folders and fixed filenames aligned with `docs/database/schema.sql`.
