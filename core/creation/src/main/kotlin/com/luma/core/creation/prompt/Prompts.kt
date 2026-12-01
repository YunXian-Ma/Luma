package com.luma.core.creation.prompt

/** Looks up and renders the camera-creation and legacy-render prompts. */
class Prompts(private val source: PromptSource) {
    /** The one-shot text-model instruction, with the user's reply language filled in. */
    fun architectSystem(locale: String): String =
        PromptTemplate.render(source.read("camera_architect/system.v1.md"), mapOf("user_locale" to locale))

    /** The final image-model instruction for applying a saved workflow to a captured photo. */
    fun cameraRenderPrompt(cameraName: String, cameraDescription: String, workflowJson: String): String =
        PromptTemplate.render(
            source.read("camera_render/final.v1.md"),
            mapOf(
                "camera_name" to cameraName,
                "camera_description" to cameraDescription,
                "workflow_json" to workflowJson,
            ),
        )
}
