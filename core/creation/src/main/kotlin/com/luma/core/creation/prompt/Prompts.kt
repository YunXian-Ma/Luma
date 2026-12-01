package com.luma.core.creation.prompt

/** Looks up and renders the legacy workflow-render prompt. */
class Prompts(private val source: PromptSource) {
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
