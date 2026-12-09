package com.luma.core.creation.prompt

import com.luma.core.workflow.SpriteSheet

/** 查找并渲染面向图像模型的提示词模板。 */
class Prompts(private val source: PromptSource) {
    /**
     * 生成 AI 相机的完整提示词指令：将共享的身份保持规则包裹在相机自身的场景提示词外层；
     * 若相机需要输出为 GIF 动画，还会追加精灵图网格布局规则。
     */
    fun aiCameraPrompt(scenePrompt: String, sprite: SpriteSheet? = null): String {
        val base = PromptTemplate.render(source.read("ai_camera/template_swap.v1.md"), mapOf("scene_prompt" to scenePrompt.trim()))
        if (sprite == null) return base
        // 当配置了精灵图网格时，拼接行列数与总帧数约束
        val grid = PromptTemplate.render(
            source.read("ai_camera/sprite_sheet.v1.md"),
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
        val base = PromptTemplate.render(source.read("ai_camera/animate_meme.v1.md"), values)
        val grid = PromptTemplate.render(
            source.read("ai_camera/sprite_sheet_no_template.v1.md"),
            values,
        )
        return base.trimEnd() + "\n\n" + grid.trim()
    }

    /** 当相机既无场景提示词也无模板参考图时，使用的默认单图风格化转换提示词。 */
    fun aiIdentityPrompt(scenePrompt: String): String =
        PromptTemplate.render(
            source.read("ai_camera/identity_image.v1.md"),
            mapOf("scene_prompt" to scenePrompt.trim()),
        )
}
