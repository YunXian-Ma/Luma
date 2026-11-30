# Prompt directory

This directory holds every prompt sent to or used by AI-assisted camera creation. Prompts are
versioned text files instead of Kotlin string literals so they can be reviewed, diffed, and
tested like code. `PromptSource` isolates how they are read (Android assets at runtime, a plain
directory read in JVM tests) so the call sites never change once a real model is wired in.

## Layout

- `camera_architect/` — prompts for the orchestrator that turns a user request into a
  `CameraWorkflow`: the system prompt (`system.v1.md`), the tool descriptions it is given
  (`tools/*.v1.md`), and few-shot examples (`examples/*.json`).
- `asset_generation/` — prompt templates sent to the image generator, one per `AssetKind`
  (`background.v1.md`, `decoration.v1.md`, `glow_texture.v1.md`).

## Naming and versioning

- File names end in a version suffix, e.g. `system.v1.md`. When the *meaning* of a prompt
  changes, add a new `v2` file instead of editing `v1` in place, so a camera created under an
  older prompt can still be traced back to the exact text that produced it.
- Tool description files are named after the tool they describe: `tools/<tool_name>.v1.md`.

## Placeholders

- Placeholders are written as a double-curly-brace name (e.g. `{{style}}`) and filled in by
  `PromptTemplate.render`.
- `camera_architect/system.v1.md` uses `{{user_locale}}`, `{{max_nodes}}`, `{{max_assets}}`.
- `asset_generation/*.v1.md` templates use `{{style}}`, `{{description}}`, `{{aspect}}`.
- Rendering fails fast: a missing value throws, and a value that itself contains `{{...}}` is
  never expanded a second time (the renderer scans the template exactly once).

## Editing

- Prompt bodies are written in English; the user's reply language is requested through the
  `{{user_locale}}` placeholder rather than by translating the prompt itself.
- Every workflow node type, parameter, and range mentioned in `system.v1.md` must stay in sync
  with `core/workflow`'s `CameraWorkflow.kt` and `WorkflowValidator.kt`.
- Every example under `camera_architect/examples/` must still pass `WorkflowValidator` for the
  asset ids it declares.
