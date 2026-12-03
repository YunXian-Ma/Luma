package com.luma.core.creation.prompt

import com.luma.core.workflow.SpriteSheet

/** Looks up and renders model-facing prompt templates. */
class Prompts(private val source: PromptSource) {
    /**
     * The full instruction for an AI camera: shared identity rules wrapped around the camera's own scene
     * prompt, plus the frame-grid rules when the camera turns its result into a GIF.
     */
    fun aiCameraPrompt(scenePrompt: String, sprite: SpriteSheet? = null): String {
        val base = PromptTemplate.render(source.read("ai_camera/template_swap.v1.md"), mapOf("scene_prompt" to scenePrompt.trim()))
        if (sprite == null) return base
        val grid = PromptTemplate.render(
            source.read("ai_camera/sprite_sheet.v1.md"),
            mapOf("rows" to "${sprite.rows}", "columns" to "${sprite.columns}", "frames" to "${sprite.frameCount}"),
        )
        return base.trimEnd() + "\n\n" + grid.trim()
    }
}
