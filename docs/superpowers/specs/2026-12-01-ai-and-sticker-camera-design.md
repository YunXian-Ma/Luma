# AI Creative and Local Sticker Cameras

- Date: 2026-12-01
- Status: Approved by user
- Supersedes the earlier remove-demo-only proposal at `2026-12-01-remove-demo-mode-design.md`.

## Intent

Replace the current native-camera-copy placeholder with two useful custom camera creation paths:

1. **AI creative camera:** create a reusable image-generation instruction once, then use an image model to generate the final image from each captured photo.
2. **Local sticker camera:** choose a pure background and optional transparent sticker layers; after capture, locally extract the person and composite the original photo's person over the background.

The local camera avoids model calls and conversation history. The AI camera uses one text-model request during creation and one image-model request for each actual capture.

## Goals

- Present AI creative and local sticker creation as distinct choices.
- Generate the AI camera's saved image prompt in one multimodal text-model request from the user's description and optional reference image. Do not have a multi-turn chat.
- Do not generate an AI preview during camera creation. The first generated image comes from a real capture.
- On AI camera capture, send the captured photo and saved generation prompt to the configured image model for the final still.
- For local sticker cameras, offer pure built-in backgrounds for beaches, oceans, lakes, and mountains, plus user-selected gallery backgrounds.
- Allow multiple sticker overlays from built-in materials and gallery images. Gallery images used as stickers must contain transparency; do not automatically cut arbitrary objects out of user images.
- After a sticker-camera capture, use the existing on-device person segmentation and workflow compositor to place the person over the background and apply overlays.
- Preserve original photos, copy imported picker files into app-private storage, and keep built-in camera processing and GIF workflows local.
- Require explicit online-AI consent for AI prompt/reference and capture-image requests. Missing configuration, missing consent, or model failures must be surfaced, never silently replaced by demo or local AI output.

## Non-goals

- An arbitrary node-graph editor or user-configurable processing pipeline.
- Live background removal in the camera viewfinder.
- AI-generated preview images during camera creation.
- Multi-turn AI conversation, animal/object segmentation, or AI-generated GIFs.
- Adding a new SQL `camera_kind` value or changing the model vendors/protocols.

## Approaches

### A. Mark the camera mode in the existing workflow JSON — selected

Add a mode discriminator to the serialized workflow configuration. Local sticker and new AI creative workflows set explicit modes; existing configurations without the discriminator keep the legacy remote-workflow behavior. This avoids changing the persisted `camera_kind` check and avoids a database migration. It requires each workflow consumer to route using the configuration mode, not only `CameraKind.AI`.

### B. Add a dedicated `CameraKind.STICKER`

This makes database queries and type checks explicit, but `camera_profile.camera_kind` is constrained to values `0..5`. It would require rebuilding/upgrading the table and migrating the schema/version. This is not selected because the requested distinction can live in the already versioned workflow JSON.

### C. Reuse the old native-camera-copy path

This would keep a creation path that stores only a renamed copy and has no follow-up workflow. It does not create either requested camera behavior and is rejected.

## Configuration and compatibility

- Extend `CameraWorkflow` with a serialized `mode` discriminator and an optional saved AI image prompt.
- New modes are `AI_CREATIVE` and `LOCAL_STICKER`.
- A missing mode in existing saved camera/work snapshots is interpreted as `LEGACY_AI_WORKFLOW`; those cameras continue through the existing remote workflow renderer. They must not be reinterpreted as local sticker cameras.
- New AI creative configurations require a non-blank saved generation prompt and contain no composition nodes; AI output is generated directly from the captured photo and prompt. New local sticker configurations must reference one background layer, zero or more transparent overlay layers, and a subject node that operates on the captured photo.
- Keep the existing `camera_kind` values and SQL schema unchanged.

## User flows

### Choosing a camera type

Replace the current generic “manual creation” action (which only copies a built-in camera's configuration) with:

- **AI creative camera**
- **Local sticker camera**

There is no third “copy native camera” creation path.

### AI creative camera

1. User enters one concise description and may attach one reference image.
2. Both text and image model endpoints must be configured before AI camera creation is offered; otherwise show a localized configuration-unavailable message and do not save a camera that cannot produce an image.
3. The existing consent dialog explains that the prompt/reference image goes to the configured text-model provider.
4. Make one multimodal text-model call. It returns a camera name, description, and reusable image-generation prompt; it does not ask follow-up questions or call asset-generation tools.
5. Show the generated prompt/camera details and a save action; do not invoke the image model for a trial.
6. On a real still capture, after consent, send the original captured photo plus the saved generation prompt to the image model. Preserve the subject's identity, face, body shape, pose, and clothing while applying the saved creative look. Register the model result as a derived work; never overwrite the original.
7. If consent is off or a request fails, show a localized error and do not fall back to local workflow rendering.

### Local sticker camera

1. User selects one background from the bundled beach/ocean/lake/mountain collection or the system photo picker.
2. User may select multiple built-in overlays or picker images with transparent pixels. Picker imports are copied into app-private storage. A picker image without transparency can be used as a background but is rejected for the sticker-overlay role.
3. The app builds the fixed local workflow: background layer, person cutout from the captured photo, then selected transparent overlays.
4. The user names and saves the camera. The viewfinder does not run segmentation; after capture, the app locally segments the person and composites the still.
5. No prompt, image, or asset is sent to an AI service for this camera type.

## Privacy and processing boundaries

- Online AI remains opt-in and can be disabled. One persistent consent covers attached reference images sent for prompt creation and real captured images sent for final rendering; do not ask again for every capture.
- Local sticker cameras remain usable without network access or model configuration.
- Built-in camera effects, existing non-AI workflows, and GIF generation remain local.
- Do not place API credentials in source or Release builds.
- On-device AI segmentation only extracts the person from the captured photo; it is not applied to backgrounds or arbitrary gallery sticker images.

## Testing and acceptance

- Existing workflow JSON without a mode parses and retains legacy remote rendering semantics.
- AI creative creation performs one text-model call without tools or follow-up turns, persists its prompt, and skips image-model preview calls.
- AI capture sends the saved prompt and original photo to the image model and fails visibly when consent/configuration is unavailable.
- Local sticker creation stores selected built-in/gallery assets, rejects non-transparent gallery overlays, and renders background + locally cut-out person + overlays after capture without invoking model clients.
- Camera settings and gallery recreation route AI creative, local sticker, legacy AI workflow, built-in portrait cutout, GIF, and effects to their intended processing paths.
- Verify database migration is not needed and Release privacy constraints remain unchanged.

## Implementation choices left

- Use the smallest existing UI/data abstractions for the two guided creation forms; do not add a generic node editor.
- Package original built-in backgrounds for the four requested landscape categories and a small transparent overlay set. Keep the visual content original and suitable as a background/foreground layer.
- Preserve the current app-private asset storage and existing `AssetNode` / `SubjectNode` / `BlendNode` format where practical; introduce no database migration.
