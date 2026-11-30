package com.luma.core.creation.prompt

import android.content.Context

private const val PROMPTS_ROOT = "prompts"

/** Reads prompt templates packaged as Android assets under `src/main/assets/prompts/`. */
class AssetPromptSource(private val context: Context) : PromptSource {
    override fun read(path: String): String =
        context.assets.open("$PROMPTS_ROOT/$path").bufferedReader().use { it.readText() }

    override fun list(dir: String): List<String> {
        val target = if (dir.isEmpty()) PROMPTS_ROOT else "$PROMPTS_ROOT/$dir"
        return context.assets.list(target)?.sorted().orEmpty()
    }
}
