# Prompt directory

Model-facing prompt templates, versioned like code. `PromptSource` isolates how they are read
(Android assets at runtime, a plain directory read in JVM tests).

## Layout

- `ai_camera/template_swap.v1.md` — the shared instruction for every AI camera. It defines the two
  input images (1 = the user's face crop for identity, 2 = the camera's template) and the identity,
  blending and output rules. Each camera's own `prompt.md` (in its resource pack under
  `feature/gallery/resource-packs/<cameraKey>/`) is inserted as `{{scene_prompt}}` and only
  describes which character to replace and what makes that template fun.

## Naming and versioning

- File names end in a version suffix, e.g. `template_swap.v1.md`. When the *meaning* of a prompt
  changes, add a new version instead of rewriting history in place.

## Placeholders

- Placeholders use a double-curly-brace name and are filled in by `PromptTemplate.render`.
- `ai_camera/template_swap.v1.md` uses `{{scene_prompt}}`.
- Rendering fails fast: a missing value throws, and a value that itself contains `{{...}}` is
  never expanded a second time (the renderer scans the template exactly once).

## Editing

- The image model (Agnes) follows Chinese instructions well; AI camera prompts are written in Chinese.
- Keep image numbering aligned with `RemoteWorkflowImageRenderer`: image 1 is identity, image 2 is the template.
