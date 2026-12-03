# AI Creative and Local Sticker Cameras Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the native-camera-copy placeholder with AI creative and local sticker camera creation, preserving originals and routing each mode to its intended renderer.

**Architecture:** Keep `CameraKind` and the database schema unchanged. Add an explicit mode and optional generation prompt to the existing versioned `CameraWorkflow` JSON; absent mode means legacy remote workflow so saved cameras keep working. AI prompt creation is one text-model request, AI capture is one image-model request, and sticker capture uses the current on-device segmentation and compositor.

**Tech Stack:** Kotlin, Kotlin Serialization, Coroutines/Flow, Android Photo Picker, Jetpack Compose, ML Kit Selfie Segmentation, existing Ktor/OpenAI-compatible model adapters, JUnit/Robolectric.

**Spec:** [2026-12-01-ai-and-sticker-camera-design.md](../specs/2026-12-01-ai-and-sticker-camera-design.md)

## Global Constraints

- On a real still capture, after consent, send the original captured photo plus the saved generation prompt to the image model.
- Preserve the subject's identity, face, body shape, pose, and clothing while applying the saved creative look.
- For local sticker cameras, offer pure built-in backgrounds for beaches, oceans, lakes, and mountains, plus user-selected gallery backgrounds.
- Gallery images used as stickers must contain transparency; do not automatically cut arbitrary objects out of user images.
- After a sticker-camera capture, use the existing on-device person segmentation and workflow compositor to place the person over the background and apply overlays.
- Preserve the original captured photo; copy picker imports into app-private storage.
- Require explicit online-AI consent for AI prompt/reference and capture-image requests. Missing configuration, missing consent, or model failures must be surfaced, never silently replaced by demo or local AI output.
- Keep built-in camera processing, existing non-AI workflows, and GIF workflows local.
- Keep the existing `camera_kind` values and SQL schema unchanged; old workflow JSON without a mode remains `LEGACY_AI_WORKFLOW`.
- Do not build an arbitrary node editor, live viewfinder segmentation, multi-turn AI chat, AI preview, animal/object segmentation, or AI-generated GIFs.

## Review Focus

- Old saved workflow JSON has no `mode`: it must retain the existing remote renderer path; test in Task 1.
- AI-created workflow has no composition nodes: a non-blank generation prompt must be sufficient, while a blank prompt is rejected; test in Tasks 1 and 3.
- AI capture occurs with consent disabled or no renderer configured: the work must fail visibly and never fall back to `WorkflowEngine`; test in Task 1.
- Gallery image is selected as a sticker without actual alpha transparency: reject it; test in Task 2.
- AI request or image generation fails: original media remains unchanged and no fake/local result is reported as successful; test in Task 3.

---

### Task 1: Add Backward-Compatible Workflow Modes and Capture Routing

**Files:**
- Modify: `core/workflow/src/main/kotlin/com/luma/core/workflow/CameraWorkflow.kt`
- Modify: `core/workflow/src/main/kotlin/com/luma/core/workflow/WorkflowConfig.kt`
- Modify: `core/workflow/src/main/kotlin/com/luma/core/workflow/WorkflowValidator.kt`
- Modify: `core/common/src/main/kotlin/com/luma/core/common/LumaError.kt`
- Test: `core/workflow/src/test/kotlin/com/luma/core/workflow/WorkflowConfigTest.kt`
- Test: `core/workflow/src/test/kotlin/com/luma/core/workflow/WorkflowValidatorTest.kt`
- Test: `core/data/src/test/kotlin/com/luma/core/data/repository/CameraCreationRulesTest.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/processor/WorkProcessor.kt`
- Create: `core/data/src/main/kotlin/com/luma/core/data/processor/WorkflowCaptureRenderer.kt`
- Test: `core/data/src/test/kotlin/com/luma/core/data/processor/WorkflowCaptureRendererTest.kt`
- Modify: `core/ui/src/main/kotlin/com/luma/core/ui/LocalizedText.kt`
- Modify: `core/ui/src/main/res/values/strings.xml`
- Modify: `core/ui/src/main/res/values-zh/strings.xml`

**Interfaces:**
- Add `CameraWorkflowMode { LEGACY_AI_WORKFLOW, AI_CREATIVE, LOCAL_STICKER }`.
- Add `CameraWorkflow.mode: CameraWorkflowMode = LEGACY_AI_WORKFLOW` and `CameraWorkflow.generationPrompt: String? = null`; this default preserves existing JSON without migration.
- `AI_CREATIVE` validation requires a non-blank `generationPrompt` and no composition nodes because final pixels come directly from the image model. Missing prompts and ignored nodes produce `WorkflowIssueCode.MISSING_GENERATION_PROMPT` and `WorkflowIssueCode.AI_CREATIVE_HAS_WORKFLOW_NODES`, respectively.
- `LOCAL_STICKER` and `LEGACY_AI_WORKFLOW` continue to validate executable workflow nodes and referenced assets.
- Add `LumaError.AI_CONSENT_REQUIRED` and `LumaError.AI_NOT_CONFIGURED` for localized capture/creation failures.
- `WorkflowCaptureRenderer(localEngine: WorkflowEngine, remoteRenderer: WorkflowImageRenderer?, remoteProcessingEnabled: () -> Boolean)` renders sticker mode locally and remote modes through the configured renderer. Remote modes fail with `AI_CONSENT_REQUIRED` when consent is off or `AI_NOT_CONFIGURED` when a renderer is unavailable.
- `WorkProcessor.workflowStill()` uses `WorkflowCaptureRenderer` for the actual mode-specific render; existing error persistence remains unchanged.

- [x] **Step 1: Write workflow mode compatibility tests**

  First add black-box `WorkflowConfigTest` cases using literal JSON strings: absent mode encodes as `LEGACY_AI_WORKFLOW`, explicit `LOCAL_STICKER` round-trips, and prompt-only `AI_CREATIVE` JSON parses. Do not reference new Kotlin enum members before they exist.

- [x] **Step 2: Run workflow and save-rule tests and confirm they fail**

  Run: `./gradlew :core:workflow:test --tests '*WorkflowConfigTest*'`

  Expected: assertions fail because the strict config parser does not yet accept or emit a mode/prompt.

- [x] **Step 3: Add backward-compatible workflow mode fields**

  Implement the exact enum and fields in the Interfaces block. Preserve strict JSON parsing and the existing `{"workflow": ...}` envelope. Keep absent-mode workflows on the legacy path.

- [x] **Step 4: Write mode validation and save-rule tests**

  Add `WorkflowValidatorTest.aiCreativeRequiresNonBlankGenerationPrompt`, `aiCreativeRejectsWorkflowNodesThatWouldBeIgnoredByDirectRendering`, and `CameraCreationRulesTest.aiCreativeMayBeSavedWithoutAssetNodesWhenPromptExists`. Assert issue codes by `.name` strings so tests compile before the corresponding new issue codes exist.

- [x] **Step 5: Run validator and save-rule tests and confirm they fail**

  Run separately so the first expected failure does not short-circuit the second:

  - `./gradlew :core:workflow:test --tests '*WorkflowValidatorTest*'`
  - `./gradlew :core:data:testDebugUnitTest --tests '*CameraCreationRulesTest*'`

  Expected: prompt-only AI config is rejected as empty, blank prompts are not reported as `MISSING_GENERATION_PROMPT`, AI nodes are accepted instead of rejected with `AI_CREATIVE_HAS_WORKFLOW_NODES`, and the AI save rule throws for a valid prompt-only configuration.

- [x] **Step 6: Implement mode-specific validation and save rules**

  Add `WorkflowIssueCode.MISSING_GENERATION_PROMPT`; allow prompt-only `AI_CREATIVE` configs only with a non-blank prompt and continue validating legacy/local sticker asset references. `CameraCreationRules` already delegates to `WorkflowValidator.requireValid`, so mode-specific validation is enforced without changing its repository implementation.

- [x] **Step 7: Write capture-routing tests**

  Add `WorkflowCaptureRendererTest.localStickerUsesLocalEngineWhenOnlineAiIsEnabled`, `aiCreativeFailsWithoutConsentInsteadOfRenderingLocally`, `aiCreativeFailsWhenRendererIsMissing`, `aiCreativeFailureDoesNotFallbackOrAlterOriginal`, and `legacyWorkflowStillUsesRemoteRenderer`. Use real `WorkflowEngine` behavior for local rendering; fake only the remote model boundary.

- [x] **Step 8: Run the renderer tests and confirm the remote/local routing assertions fail**

  Run: `./gradlew :core:data:testDebugUnitTest --tests '*WorkflowCaptureRendererTest*'`

  Expected: current worker rendering has no reusable mode router, so the new renderer tests fail to compile or the expected route assertions fail.

- [x] **Step 9: Route saved works by workflow mode**

  Add `AI_CONSENT_REQUIRED` and `AI_NOT_CONFIGURED` to `LumaError`, map both to localized UI strings, implement `WorkflowCaptureRenderer`, and call it from `WorkProcessor.workflowStill()`. Check remote availability and consent before loading/rendering an AI capture; do not fall back to the local engine for AI modes.

- [x] **Step 10: Run all Task 1 targeted tests**

  Run: `./gradlew :core:workflow:test --tests '*WorkflowConfigTest*' --tests '*WorkflowValidatorTest*' :core:data:testDebugUnitTest --tests '*CameraCreationRulesTest*' --tests '*WorkflowCaptureRendererTest*' :core:ui:compileDebugKotlin`

  Expected: old configs remain legacy remote workflows; AI, sticker, and legacy routes behave as specified; both new domain errors are localized and compile through `core:ui`.

### Task 2: Build the Local Sticker Asset Catalog and Workflow

**Files:**
- Create: `core/workflow/src/main/kotlin/com/luma/core/workflow/LocalStickerWorkflowFactory.kt`
- Test: `core/workflow/src/test/kotlin/com/luma/core/workflow/LocalStickerWorkflowFactoryTest.kt`
- Create: `core/image/src/main/kotlin/com/luma/core/image/TransparentStickerValidator.kt`
- Test: `core/image/src/test/kotlin/com/luma/core/image/TransparentStickerValidatorTest.kt`
- Create: `core/data/src/main/kotlin/com/luma/core/data/repository/LocalStickerAssetImporter.kt`
- Create: `core/data/src/test/kotlin/com/luma/core/data/repository/StickerAssetImportTest.kt`
- Create: `feature/gallery/src/main/res/drawable/sticker_background_beach.xml`
- Create: `feature/gallery/src/main/res/drawable/sticker_background_ocean.xml`
- Create: `feature/gallery/src/main/res/drawable/sticker_background_lake.xml`
- Create: `feature/gallery/src/main/res/drawable/sticker_background_mountain.xml`
- Create: `feature/gallery/src/main/res/drawable/sticker_overlay_petals.xml`
- Create: `feature/gallery/src/main/res/drawable/sticker_overlay_sparkles.xml`

**Interfaces:**
- `LocalStickerWorkflowFactory.create(backgroundAssetId: Long, overlayAssetIds: List<Long>): CameraWorkflow` returns a `LOCAL_STICKER` workflow with the selected background, captured-photo `SubjectNode`, person-over-background blend, and ordered transparent overlay layers.
- `TransparentStickerValidator.hasTransparency(bitmap: Bitmap): Boolean` returns true only when at least one pixel has alpha below 255.
- `LocalStickerAssetImporter(fileStore: LumaFileStore, assetStore: AssetStore).importSticker(uri: Uri, kind: AssetKind, draftKey: String): GeneratedAsset` copies the picker file into app-private storage, validates transparency for `DECORATION`, stores the normalized asset through `AssetStore`, and cleans its temporary copy on success or failure.

- [x] **Step 1: Write workflow factory tests**

  Add tests asserting the returned mode is `LOCAL_STICKER`, the background asset is the base, the subject is cut from `photo` and layered over that background, overlays appear in the requested order, and the final output points to the last layer.

- [x] **Step 2: Run workflow factory tests and confirm they fail**

  Run: `./gradlew :core:workflow:test --tests '*LocalStickerWorkflowFactoryTest*'`

  Expected: compilation fails because the factory does not exist.

- [x] **Step 3: Implement the fixed local sticker workflow**

  Add the factory using existing `AssetNode`, `SubjectNode`, and `BlendNode`; do not add arbitrary node ordering or a general graph editor.

- [x] **Step 4: Write alpha-validation tests**

  Add tests for a bitmap with transparent pixels, a fully opaque bitmap, and a PNG-format bitmap whose pixels are all opaque.

- [x] **Step 5: Run alpha-validation tests and confirm they fail**

  Run: `./gradlew :core:image:testDebugUnitTest --tests '*TransparentStickerValidatorTest*'`

  Expected: compilation fails because the validator does not exist.

- [x] **Step 6: Write picker import tests and verify their failure**

  Assert a picker background is copied into app-private storage and passed to `AssetStore`, an alpha-bearing PNG is accepted as an overlay, and an opaque image is rejected without invoking `AssetStore`. Run: `./gradlew :core:data:testDebugUnitTest --tests '*StickerAssetImportTest*'`.

  Expected: failures expose the missing import API/validation.

- [x] **Step 7: Implement alpha validation and picker asset import**

  Validate actual pixel alpha, not filename/extension alone. Save accepted imported images into app-private asset storage and register them with the correct `BACKGROUND` or `DECORATION` kind through the existing `AssetStore` boundary. Package the four original landscape backgrounds and transparent overlays as hand-authored Android vector drawables; use no external copyrighted image assets.

- [x] **Step 8: Run workflow and asset tests**

  Run: `./gradlew :core:workflow:test --tests '*LocalStickerWorkflowFactoryTest*' :core:image:testDebugUnitTest --tests '*TransparentStickerValidatorTest*' :core:data:testDebugUnitTest --tests '*StickerAssetImportTest*' :feature:gallery:compileDebugLibraryResources`

  Expected: workflow topology, transparent sticker validation, safe picker copying, and bundled vector resources all pass.

### Task 3: Generate AI Camera Prompts Once and Render Captures Directly

**Files:**
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/remote/RemoteCameraArchitect.kt`
- Modify: `core/creation/src/main/assets/prompts/camera_architect/system.v1.md`
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CameraArchitect.kt`
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CreationRequest.kt`
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/architect/CreationEvent.kt`
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/remote/ConsentAwareCameraArchitect.kt`
- Modify: `core/creation/src/main/kotlin/com/luma/core/creation/prompt/Prompts.kt`
- Modify: `core/creation/src/test/kotlin/com/luma/core/creation/prompt/PromptFilesTest.kt`
- Modify: `core/creation/src/main/assets/prompts/README.md`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/creation/CameraCreation.kt`
- Modify: `app/src/main/kotlin/com/luma/app/LumaApplication.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/processor/RemoteWorkflowImageRenderer.kt`
- Test: `core/creation/src/test/kotlin/com/luma/core/creation/remote/RemoteCameraArchitectTest.kt`
- Test: `core/creation/src/test/kotlin/com/luma/core/creation/remote/ConsentAwareCameraArchitectTest.kt`
- Test: `core/data/src/test/kotlin/com/luma/core/data/processor/RemoteWorkflowImageRendererTest.kt`
- Modify: `core/creation/build.gradle.kts`
- Modify: `gradle/libs.versions.toml`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/ScriptedArchitect.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/Recipe.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/architect/RecipeBook.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/assets/ProceduralAssetService.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/AssetProcessingService.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/GenerateAssetTool.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/ListAssetsTool.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/Tool.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/ToolDispatcher.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/tools/ToolRegistry.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/provider/ConsentAwareAssetProcessingService.kt`
- Delete: `core/creation/src/main/kotlin/com/luma/core/creation/provider/ImageModelAssetProcessingService.kt`
- Delete: `core/creation/src/main/assets/prompts/camera_architect/tools/generate_asset.v1.md`
- Delete: `core/creation/src/main/assets/prompts/camera_architect/tools/list_assets.v1.md`
- Delete: `core/creation/src/main/assets/prompts/asset_generation/background.v1.md`
- Delete: `core/creation/src/main/assets/prompts/asset_generation/decoration.v1.md`
- Delete: `core/creation/src/main/assets/prompts/asset_generation/glow_texture.v1.md`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/architect/ScriptedArchitectTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/architect/RecipeFilesTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/architect/ArchitectFakes.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/assets/ProceduralAssetServiceTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/tools/ToolDispatcherTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/tools/GenerateAssetToolTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/tools/ToolPromptsTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/tools/ToolFakes.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/provider/ConsentAwareAssetProcessingServiceTest.kt`
- Delete: `core/creation/src/test/kotlin/com/luma/core/creation/provider/ImageModelAssetProcessingServiceTest.kt`
- Delete: `core/creation/src/main/assets/prompts/recipes/anime-sakura.json`
- Delete: `core/creation/src/main/assets/prompts/recipes/cyber-neon.json`
- Delete: `core/creation/src/main/assets/prompts/recipes/energy-blue.json`
- Delete: `core/creation/src/main/assets/prompts/recipes/fallback.json`
- Delete: `core/creation/src/main/assets/prompts/recipes/retro-film.json`

**Interfaces:**
- `CreationRequest` contains the single user description, locale, and optional reference image; it has no `answers` history.
- `CameraArchitect.design(request: CreationRequest): Flow<CreationEvent>` no longer accepts a tool dispatcher/context.
- A successful one-shot AI design returns `CameraDesign` containing a workflow marked `AI_CREATIVE` with its non-blank `generationPrompt`; no question or tool-call turn is returned.
- `RemoteWorkflowImageRenderer.render()` handles `AI_CREATIVE` with the stored prompt and captured photo only, while retaining asset/workflow-based prompt rendering for `LEGACY_AI_WORKFLOW`.

- [x] **Step 1: Write one-shot architect tests**

  Rewrite `RemoteCameraArchitectTest` to assert one `TextModelClient.complete()` call with no tools, multimodal reference inclusion when supplied, a final saved generation prompt, no question/tool events, and explicit failure for malformed or blank-prompt responses.

- [x] **Step 2: Run the architect tests and confirm they fail**

  Run: `./gradlew :core:creation:testDebugUnitTest --tests '*RemoteCameraArchitectTest*'`

  Expected: current tool-loop request and response contract fails the single-shot assertions.

- [x] **Step 3: Implement the one-shot prompt architect**

  Update the prompt contract to return camera name, description, and a reusable image-generation prompt. Make exactly one multimodal text request with an empty tool list; do not ask follow-up questions or generate assets. Remove the `answers` field and tool dispatcher/context parameters from the creation request/architect path.

- [x] **Step 4: Write the direct image-renderer test**

  Add `RemoteWorkflowImageRendererTest.aiCreativeUsesStoredPromptAndOnlyTheCapturedPhoto`; assert the model receives the saved prompt, correct captured-photo reference, and no workflow asset references. Keep the existing legacy workflow asset-order test.

- [x] **Step 5: Run the renderer test and confirm it fails**

  Run: `./gradlew :core:data:testDebugUnitTest --tests '*RemoteWorkflowImageRendererTest*'`

  Expected: current renderer builds an instruction from workflow JSON and includes workflow assets.

- [x] **Step 6: Implement AI prompt rendering and remove obsolete demo/tool wiring**

  Dispatch AI captures using `generationPrompt`; keep legacy remote workflow behavior unchanged. Remove the scripted demo/tool path and its prompt assets only after all callers have moved to one-shot prompting or local sticker asset import.

- [x] **Step 7: Run creation and data tests**

  Run: `./gradlew :core:creation:testDebugUnitTest :core:data:testDebugUnitTest`

  Expected: new one-shot behavior and existing provider/legacy-rendering behavior pass.

### Task 4: Replace the Placeholder Creation Entry with the Two Guided Flows

**Files:**
- Modify: `app/src/main/kotlin/com/luma/app/LumaNavHost.kt`
- Create: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/CameraCreationChoiceScreen.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/create/CreateCameraViewModel.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/create/CreateCameraChatScreen.kt`
- Modify: `feature/camera/src/main/kotlin/com/luma/feature/camera/create/CreateReducer.kt`
- Modify: `feature/gallery/src/main/kotlin/com/luma/feature/gallery/CreateCameraScreen.kt`
- Modify: `core/data/src/main/kotlin/com/luma/core/data/repository/CameraRepository.kt`
- Modify: `feature/camera/src/main/res/values/strings.xml`
- Modify: `feature/camera/src/main/res/values-zh/strings.xml`
- Modify: `feature/gallery/src/main/res/values/strings.xml`
- Modify: `feature/gallery/src/main/res/values-zh/strings.xml`
- Modify: `core/ui/src/main/kotlin/com/luma/core/ui/LocalizedText.kt`
- Modify: `core/ui/src/main/kotlin/com/luma/core/ui/camera/CameraCover.kt`
- Modify: `core/ui/src/main/res/values/strings.xml`
- Modify: `core/ui/src/main/res/values-zh/strings.xml`
- Test: `feature/camera/src/test/kotlin/com/luma/feature/camera/create/CreateReducerTest.kt`

**Interfaces:**
- Camera creation begins with two explicit choices: AI creative or local sticker.
- AI creation is a single form submission plus optional reference image, consent, one prompt-generation result, camera name, and save; it has no chat history, tool rows, or AI trial image.
- Local sticker creation selects exactly one background and zero or more overlays, supports the four bundled background categories and Photo Picker imports, validates overlay transparency, and saves through the same custom-camera repository with mode `LOCAL_STICKER`.
- If both model endpoints are not configured, AI creation is unavailable with a localized message; local sticker creation remains available.

- [x] **Step 1: Add UI state tests for single-shot creation outcomes**

  Update `CreateReducerTest` with `aiCreativeFinalTransitionsToReadyToSaveWithoutTrial` and `localStickerFinalRetainsLocalPreviewStage`. Assert AI final state proceeds to naming/saving without a trial state, while local sticker final may show its local preview.

- [x] **Step 2: Run the reducer tests and confirm the AI-state assertion fails**

  Run: `./gradlew :feature:camera:testDebugUnitTest --tests '*CreateReducerTest*'`

  Expected: the current reducer puts every final design into `PREVIEW`, so the AI `READY_TO_SAVE` assertion fails.

- [x] **Step 3: Implement the two-choice creation entry**

  Add a two-choice screen and routes for AI creative and local sticker cameras. Replace the old generic native-camera-copy screen and remove `CameraRepository.createCustom()` if the reference search confirms it has no other caller.

- [x] **Step 4: Implement the one-shot AI creation screen**

  Keep the reference image picker and explicit online consent. Replace chat/answer/tool UI with one request form and prompt/name confirmation; do not call `CameraCreation.trial()` for AI mode. Set `Stage.READY_TO_SAVE` for `AI_CREATIVE` and retain `Stage.PREVIEW` only for local sticker designs; show distinct camera covers for the two serialized modes.

- [x] **Step 5: Implement the fixed local sticker creation screen**

  Let users choose the four built-in landscape backgrounds or a gallery background, add multiple built-in/gallery transparent overlays, set a camera name, and save the generated local workflow. Do not expose raw JSON or arbitrary node ordering.

- [x] **Step 6: Add localized states and remove stale manual/demo copy**

  Localize endpoint unavailable, consent required, invalid transparent overlay, and save errors in English and Chinese. Remove text promising demo mode or describing the old native-copy flow. Preserve one persisted opt-in that covers prompt/reference uploads during AI camera creation and photo uploads during later captures; users can revoke it at any time.

- [x] **Step 7: Run reducer and feature module tests**

  Run: `./gradlew :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest :core:creation:testDebugUnitTest`

  Expected: UI modules compile, localized resources resolve, and focused state/model tests pass.

### Task 5: Update Documentation and Verify End-to-End Compatibility

**Files:**
- Modify: `README.md`
- Verify: `docs/database/schema.sql`
- Verify: `core/database/src/main/kotlin/com/luma/core/database/migration/Migrations.kt`
- Verify: built-in capture, GIF, legacy workflow, and camera recreation routing.

- [x] **Step 1: Update current product and privacy documentation**

  Describe the AI creative and local sticker camera flows, landscape/transparent material rules, one-shot prompt generation, capture-time image generation, explicit consent, and local-only built-in/GIF processing. Remove the JSON-schema generator dependency row if Task 3 removes that dependency.

- [x] **Step 2: Run relevant module tests and database migration verification**

  Run: `./gradlew :core:workflow:test :core:image:testDebugUnitTest :core:creation:testDebugUnitTest :core:data:testDebugUnitTest :feature:camera:testDebugUnitTest :feature:gallery:testDebugUnitTest`

  Run: `python docs/database/verify_migrations.py`

  Expected: all tests pass, legacy workflow configs decode as `LEGACY_AI_WORKFLOW`, and schema/migrations remain unchanged and consistent.

- [x] **Step 3: Build Debug and verify privacy manifests**

  Run: `./gradlew :app:assembleDebug :app:verifyDebugPrivacy :app:verifyReleasePrivacy`

  Expected: Debug compiles, Release has no model secrets/network permission, AI mode remains opt-in, and local sticker mode adds no network requirement.

- [x] **Step 4: Check the final change set**

  Run: `git diff --check` and inspect `git status --short`.

  Expected: no whitespace errors or unrelated files.
