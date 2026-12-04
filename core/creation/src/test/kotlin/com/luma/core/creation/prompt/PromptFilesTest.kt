package com.luma.core.creation.prompt

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

private val KNOWN_PLACEHOLDERS = setOf("scene_prompt", "rows", "columns", "frames")

private fun markdownFiles(dir: File): List<File> = dir.listFiles().orEmpty().flatMap {
    if (it.isDirectory) markdownFiles(it) else if (it.extension == "md") listOf(it) else emptyList()
}

class PromptFilesTest {
    private val source = FilePromptSource()
    private val prompts = Prompts(source)

    @Test
    fun everyPromptFileUsesOnlyKnownPlaceholders() {
        val root = File("src/main/assets/prompts")

        markdownFiles(root).forEach { file ->
            val placeholders = PromptTemplate.placeholders(file.readText())
            val unknown = placeholders - KNOWN_PLACEHOLDERS
            assertTrue("${file.path} has unknown placeholders: $unknown", unknown.isEmpty())
        }
    }

    @Test
    fun aiCameraPromptWrapsTheSceneInTheSharedIdentityRules() {
        val rendered = prompts.aiCameraPrompt("  目标角色：通缉令上的牛仔。  ")

        assertTrue(rendered.contains("参考图 1（用户输入）"))
        assertTrue(rendered.trimEnd().endsWith("目标角色：通缉令上的牛仔。"))
    }
}
