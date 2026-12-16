package com.luma.core.creation.prompt

import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.SpriteSheet

/** 查找并渲染面向图像模型的提示词模板。 */
class Prompts(private val source: PromptSource) {
    /** 与参考图发送逻辑共用工作流快照。只有显式配置 sprite 才注入分格要求。 */
    fun forWorkflow(workflow: CameraWorkflow, scenePrompt: String): String {
        val sprite = workflow.sprite
        return when {
            workflow.shouldIncludeReferenceImage -> aiCameraPrompt(scenePrompt, sprite)
            sprite != null -> aiAnimationPrompt(scenePrompt, sprite)
            else -> aiIdentityPrompt(scenePrompt)
        }
    }

    fun aiCameraPrompt(scenePrompt: String, sprite: SpriteSheet? = null): String {
        val base = PromptTemplate.render(
            source.read("ai_camera/template_swap.md"),
            mapOf("scene_prompt" to scenePrompt.trim()),
        )
        if (sprite == null) return base
        // 当配置了精灵图网格时，拼接行列数与总帧数约束
        val grid = PromptTemplate.render(
            source.read("ai_camera/sprite_sheet.md"),
            mapOf("rows" to "${sprite.rows}", "columns" to "${sprite.columns}", "frames" to "${sprite.frameCount}"),
        )
        return base.trimEnd() + "\n\n" + grid.trim()
    }

    /** 无模板参考图时的动画相机提示词：仅将拍摄的人像作为唯一图像输入。 */
    fun aiAnimationPrompt(scenePrompt: String, sprite: SpriteSheet): String {
        val values = mapOf(
            "scene_prompt" to scenePrompt.trim(),
            "rows" to "${sprite.rows}",
            "columns" to "${sprite.columns}",
            "frames" to "${sprite.frameCount}",
        )
        val base = PromptTemplate.render(source.read("ai_camera/animate_meme.md"), values)
        val grid = PromptTemplate.render(
            source.read("ai_camera/sprite_sheet_no_template.md"),
            values,
        )
        return base.trimEnd() + "\n\n" + grid.trim()
    }

    /** 当相机既无场景提示词也无模板参考图时，使用的默认单图风格化转换提示词。 */
    fun aiIdentityPrompt(scenePrompt: String): String =
        PromptTemplate.render(
            source.read("ai_camera/identity_image.md"),
            mapOf("scene_prompt" to scenePrompt.trim()),
        )
}
