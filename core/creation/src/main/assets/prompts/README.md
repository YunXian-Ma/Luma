# Prompt directory

This directory holds the prompts used by AI camera creation and legacy workflow rendering. Prompts
are versioned text files instead of Kotlin string literals so they can be reviewed, diffed, and
tested like code. `PromptSource` isolates how they are read (Android assets at runtime, a plain
directory read in JVM tests).

## Layout

- `camera_architect/system.v1.md` — the single-turn multimodal instruction that turns a user brief
  into a reusable image-generation prompt.
- `camera_render/final.v1.md` — the legacy renderer instruction for already-saved workflow cameras.

## Naming and versioning

- File names end in a version suffix, e.g. `system.v1.md`. When the *meaning* of a prompt
  changes, add a new `v2` file instead of editing `v1` in place, so a camera created under an
  older prompt can still be traced back to the exact text that produced it.
## Placeholders

- Placeholders use a double-curly-brace name and are filled in by `PromptTemplate.render`.
- `camera_architect/system.v1.md` uses `{{user_locale}}`.
- `camera_render/final.v1.md` uses `{{camera_name}}`, `{{camera_description}}`, and `{{workflow_json}}`.
- Rendering fails fast: a missing value throws, and a value that itself contains `{{...}}` is
  never expanded a second time (the renderer scans the template exactly once).

## Editing

- Prompt bodies are written in English; the user's reply language is requested through the
  `{{user_locale}}` placeholder rather than by translating the prompt itself.
- Keep the architect's exact JSON response contract in sync with `RemoteCameraArchitect`.
- Keep the legacy workflow render prompt aligned with `CameraWorkflow.kt` and `WorkflowValidator.kt`.
