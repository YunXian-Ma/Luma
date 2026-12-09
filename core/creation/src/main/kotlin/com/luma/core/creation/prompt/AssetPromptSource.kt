package com.luma.core.creation.prompt

import android.content.Context

private const val PROMPTS_ROOT = "prompts"

/** 从 Android `src/main/assets/prompts/` 目录读取打包的提示词模板。 */
class AssetPromptSource(private val context: Context) : PromptSource {
    /** 读取指定相对路径的提示词模板文本。 */
    override fun read(path: String): String =
        context.assets.open("$PROMPTS_ROOT/$path").bufferedReader().use { it.readText() }

    /** 列出指定子目录下的直接文件名（不递归），按字典序排序。 */
    override fun list(dir: String): List<String> {
        val target = if (dir.isEmpty()) PROMPTS_ROOT else "$PROMPTS_ROOT/$dir"
        return context.assets.list(target)?.sorted().orEmpty()
    }
}
