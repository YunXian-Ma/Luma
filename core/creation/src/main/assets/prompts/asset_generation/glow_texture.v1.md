# Glow texture image

Generate a glow texture for a custom camera's `glow`/`blend` layer — a soft light shape that will
be composited with a `screen` or `add` blend mode.

- Style: {{style}}
- Description: {{description}}
- Aspect ratio: {{aspect}}

The image MUST be on a pure black background (#000000): only the glow itself should be bright, so
that a `screen`/`add` blend adds light without darkening anything, since black contributes nothing
under those blend modes.
