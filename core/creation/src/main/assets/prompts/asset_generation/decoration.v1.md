# Decoration image

Generate a decoration image for a custom camera's `asset` layer — a foreground element composited
over the subject (e.g. petals, confetti, light leaks, props).

- Style: {{style}}
- Description: {{description}}
- Aspect ratio: {{aspect}}

The image MUST have a transparent background: only the decoration itself should be opaque, with
every other pixel fully transparent (alpha = 0), so it can be blended over the subject without
covering them in a solid color.
