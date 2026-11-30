# generate_asset

Generates one new image asset and returns its asset id. Call this before referencing that id in
an `asset` node of the final workflow.

Parameters:

- `kind` — one of `background`, `decoration`, `glow_texture`. Must match the role the asset will
  play in the workflow (e.g. a `background` asset is meant for a full-frame `asset` node behind
  the subject; a `decoration` asset is meant to be blended over the subject; a `glow_texture`
  asset is meant for a `glow`/`blend` node using a `screen` or `add` blend mode).
- `style` — a short style label, e.g. `"anime"`, `"cyberpunk neon"`, `"vintage film"`.
- `description` — a concrete description of what should appear in the image.
- `aspect` — the target aspect ratio, e.g. `"9:16"`, `"1:1"`.
- `referenceAssetId` (optional) — the id of a previously generated asset to stay visually
  consistent with (e.g. a matching color palette).

Returns the new asset's id, kind, width, and height on success, or a language-neutral error code
on failure.
