# Prompt directory

Model-facing prompt templates, versioned like code. `PromptSource` isolates how they are read
(Android assets at runtime, a plain directory read in JVM tests).

## Layout

- `ai_camera/template_swap.v1.md` — the shared instruction for template-based AI cameras. It defines
  the two input images (1 = the configured user image, 2 = the camera's template) and the identity,
  blending and output rules. Each camera's own `prompt.md` (in its resource pack under
  `feature/gallery/resource-packs/<cameraKey>/`) is inserted as `{{scene_prompt}}` and only
  describes which character to replace and what makes that template fun.
- `ai_camera/animate_meme.v1.md` — shared instructions for a text-prompt-only sprite-sheet camera.
  It uses the configured user image as identity input and creates a new animation grid from scratch;
  the resource pack contains only `prompt.md` (no template image).
- `ai_camera/sprite_sheet_no_template.v1.md` — grid layout rules for prompt-only animations; unlike the
  template-swap grid rules, it does not refer to a second image.
- `ai_camera/identity_image.v1.md` — default instructions for an AI camera with no template, sprite
  grid, or custom scene prompt.

## Naming and versioning

- File names end in a version suffix, e.g. `template_swap.v1.md`. When the *meaning* of a prompt
  changes, add a new version instead of rewriting history in place.

## Placeholders

- Placeholders use a double-curly-brace name and are filled in by `PromptTemplate.render`.
- `ai_camera/template_swap.v1.md` uses `{{scene_prompt}}`.
- `ai_camera/animate_meme.v1.md` uses `{{scene_prompt}}`, `{{rows}}`, `{{columns}}`, and `{{frames}}`.
- `ai_camera/sprite_sheet_no_template.v1.md` uses `{{rows}}`, `{{columns}}`, and `{{frames}}`.
- `ai_camera/identity_image.v1.md` uses `{{scene_prompt}}`.
- Rendering fails fast: a missing value throws, and a value that itself contains `{{...}}` is
  never expanded a second time (the renderer scans the template exactly once).

## Editing

- The image model (Agnes) follows Chinese instructions well; AI camera prompts are written in Chinese.
- `CameraWorkflow` stores optional per-camera input, reference, prompt, grid-splitting, and GIF-encoding
  choices; keep shared prompts compatible with the configured user-image mode.
- Keep image numbering aligned with `RemoteWorkflowImageRenderer`: image 1 is the configured user input,
  image 2 is included only when `includeReferenceImage` is enabled.
