package com.luma.core.creation.prompt

/** Looks up and renders model-facing prompt templates. */
class Prompts(private val source: PromptSource) {
    /** The full instruction for an AI camera: shared identity rules wrapped around the camera's own scene prompt. */
    fun aiCameraPrompt(scenePrompt: String): String =
        PromptTemplate.render(source.read("ai_camera/template_swap.v1.md"), mapOf("scene_prompt" to scenePrompt.trim()))
}
