package com.luma.core.creation.prompt

import com.luma.core.model.camera.AssetKind
import com.luma.core.workflow.WorkflowLimits

/** Looks up and renders the prompts used by the camera architect and asset generation. */
class Prompts(private val source: PromptSource) {
    /** The architect's system prompt, with limits from [WorkflowLimits] and the reply language filled in. */
    fun architectSystem(locale: String): String {
        val template = source.read("camera_architect/system.v1.md")
        return PromptTemplate.render(
            template,
            mapOf(
                "user_locale" to locale,
                "max_nodes" to WorkflowLimits.MAX_NODES.toString(),
                "max_assets" to WorkflowLimits.MAX_ASSETS_PER_CAMERA.toString(),
            ),
        )
    }

    /** The description given to the architect for the tool named [toolName] (e.g. `"generate_asset"`). */
    fun toolDescription(toolName: String): String = source.read("camera_architect/tools/$toolName.v1.md")

    /** The image-generation prompt for one asset of [kind]. */
    fun assetPrompt(kind: AssetKind, style: String, description: String, aspect: String): String {
        val fileName = when (kind) {
            AssetKind.BACKGROUND -> "background"
            AssetKind.DECORATION -> "decoration"
            AssetKind.GLOW_TEXTURE -> "glow_texture"
        }
        val template = source.read("asset_generation/$fileName.v1.md")
        return PromptTemplate.render(template, mapOf("style" to style, "description" to description, "aspect" to aspect))
    }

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
