# list_assets

Lists the image assets generated so far in this conversation, so you can reuse one instead of
generating a duplicate.

Parameters:

- `kind` (optional) — if given, only list assets of this kind (`background`, `decoration`, or
  `glow_texture`).

Returns, for each matching asset, its id, kind, width, and height.
