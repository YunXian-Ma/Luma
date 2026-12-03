# Remove Demo Camera-Creation Mode

> Superseded by [AI Creative and Local Sticker Cameras](./2026-12-01-ai-and-sticker-camera-design.md); do not implement this narrower proposal.

## Intent

Remove scripted AI and procedurally drawn image materials from the camera-creation experience so generated cameras are genuinely designed by the configured remote models.

## Goals

- Route camera design and generated materials through configured remote text and image model clients only.
- Keep the existing explicit consent before prompts, reference images, captured photos, or generated materials are sent to the configured provider.
- If consent is absent or endpoint configuration is unavailable, explain what is needed and do not silently create a demo result.
- Keep built-in camera processing, GIF creation, and non-AI workflows local.
- Remove demo-mode copy and local-demo routing tests; retain tests for consent, unavailable configuration, and error presentation.

## Non-goals

- Changing model vendors, API protocol, endpoints, or model configuration.
- Sending built-in camera captures or GIF frames to a model.
- Removing the local image-processing engine used for previews or non-AI camera workflows.

## Approaches

1. **Remove the demo implementation (chosen):** use the remote architect and image service only; surface missing configuration or consent explicitly. This prevents fake AI results and matches the request.
2. **Hide only the demo UI:** keep silently generating scripted designs and procedural artwork. Rejected because it preserves the behavior the user asked to remove.

## UX and behavior

- Keep a clearly named online-AI control and the existing consent dialog; it no longer switches to a demo implementation.
- When online AI is disabled, show it as off and do not accept a design request until consent is granted.
- When required model configuration is missing, show a localized configuration-unavailable message and do not invoke local substitutes.
- When online AI is disabled or unavailable, saved AI-workflow camera captures fail visibly instead of falling back to local workflow rendering.
- Remove the scripted architect and procedural asset generator from production wiring. Remove their dedicated demo tests and recipe assets only if no remaining caller uses them.
- Preserve the existing remote image-rendering behavior for user-created workflow cameras only; built-in effects and GIF processing remain on-device.

## Constraints

- Keep provider-neutral model contracts and provider-specific adapters behind those contracts.
- Do not put credentials into source control or Release builds.
- Do not silently fall back to local demo output after network or model errors.
- Keep trial previews and explicitly non-AI workflows local; block AI-workflow capture output when remote rendering is unavailable.
