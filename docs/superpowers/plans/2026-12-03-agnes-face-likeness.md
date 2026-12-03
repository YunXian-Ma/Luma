# Agnes Face Likeness Prompt Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Improve face-identity resemblance in the `ai-summer-cartoon` Agnes prompt while retaining the sample image's style and character design.

**Architecture:** Edit only the camera's Markdown prompt. Keep the existing two-image request unchanged; use clear natural-language image roles because the checked Agnes Image 2.0/2.1 API docs do not document a per-image face-weight parameter.

**Tech Stack:** Markdown resource, Gradle resource-pack tests.

**Spec:** [Agnes Face Likeness Prompt Design](../specs/2026-12-03-agnes-face-likeness-design.md)

## Global Constraints

- Reference image 1 supplies face identity and recognizable facial features only.
- Reference image 2 controls hairstyle, skin tone, expression, makeup, clothing, composition, scene, lighting, colors, and style.
- Do not add undocumented numeric image-weight parameters or change the image request structure.

## Review Focus

- Different head angle or perspective: adapt reference-image-1 facial structure naturally to the example pose.
- Face likeness versus style transfer: retain recognizable facial features without making the face look photo-pasted.
- Example styling: keep its skin tone, expression, makeup, hair, outfit, pose, and lighting.
- Occlusion: keep eyes, nose, and mouth visible and unobstructed.
- Subject count: retain one subject and do not add duplicate characters or borders.

---

### Task 1: Strengthen the AI Summer Cartoon Face Prompt

**Files:**
- Modify: `feature/gallery/resource-packs/ai-summer-cartoon/prompt.md`

**Interfaces:**
- Consumes: Reference image 1 as the person-identity source and reference image 2 as the full-scene/style template.
- Produces: A prompt that prioritizes recognizable face identity from reference image 1 while leaving all other visual attributes to reference image 2.

- [x] **Step 1: Update the prompt hierarchy**

  State that facial identity and recognizable facial structure from reference image 1 are the highest-priority identity requirements. Keep skin tone, expression, makeup, hairstyle, pose, clothing, and scene tied to reference image 2. Do not add unsupported weight syntax or alter prompt scope for the other cameras.

- [x] **Step 2: Check Markdown formatting**

  Run: `git diff --check -- feature/gallery/resource-packs/ai-summer-cartoon/prompt.md`
  Expected: no whitespace errors.

- [x] **Step 3: Verify the packaged resource**

  Run: `./gradlew :feature:gallery:testDebugUnitTest --tests '*StickerBackgroundResourcesTest*'`
  Expected: `BUILD SUCCESSFUL`; the camera ZIP still contains its nonblank `prompt.md`.

- [ ] **Step 4: Review a generated sample with Agnes**

  On a device using the configured Agnes endpoint, review a case where the input face and example face have different features or head angles. Confirm the face remains recognizable from reference image 1, adapts naturally to reference image 2's perspective and style, keeps its eyes/nose/mouth visible, and follows the example for skin tone, expression, makeup, hair, clothing, and composition. Confirm there is one subject with no duplicate or border. This model-output check cannot be established by the local resource-pack test.
