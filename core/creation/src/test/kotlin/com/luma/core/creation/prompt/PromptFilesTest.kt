package com.luma.core.creation.prompt

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val KNOWN_PLACEHOLDERS = setOf("user_locale", "camera_name", "camera_description", "workflow_json")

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
    fun architectSystemRendersWithoutLeftovers() {
        val rendered = prompts.architectSystem("zh-CN")

        assertTrue(PromptTemplate.placeholders(rendered).isEmpty())
        assertTrue(rendered.contains("zh-CN"))
    }

    @Test
    fun architectSystemRequiresOneShotGenerationPromptEnvelope() {
        val rendered = prompts.architectSystem("zh-CN")

        assertTrue(rendered.contains("\"type\":\"final\""))
        assertTrue(rendered.contains("\"generationPrompt\""))
        assertFalse(rendered.contains("\"type\":\"question\""))
        assertTrue(rendered.contains("Do not ask questions"))
    }

    @Test
    fun legacyCameraRenderPromptIncludesItsCameraAndWorkflow() {
        val workflow = """{"version":1,"nodes":[{"type":"grade"}],"output":"grade"}"""

        val rendered = prompts.cameraRenderPrompt("Legacy camera", "soft colors", workflow)

        assertTrue(rendered.contains("Legacy camera"))
        assertTrue(rendered.contains("soft colors"))
        assertTrue(rendered.contains(workflow))
    }
}
