package com.luma.core.creation.prompt

import com.luma.core.model.camera.AssetKind
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.WorkflowJson
import com.luma.core.workflow.WorkflowValidator
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertTrue
import org.junit.Test

private val KNOWN_PLACEHOLDERS = setOf(
    "user_locale", "max_nodes", "max_assets", "style", "description", "aspect",
    "camera_name", "camera_description", "workflow_json",
)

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
    fun architectSystemRequiresQuestionOrFinalJsonEnvelope() {
        val rendered = prompts.architectSystem("zh-CN")

        assertTrue(rendered.contains("\"type\":\"question\""))
        assertTrue(rendered.contains("\"type\":\"final\""))
        assertTrue(rendered.contains("\"workflow\""))
    }

    @Test
    fun assetPromptsRenderForEveryKind() {
        AssetKind.entries.forEach { kind ->
            val rendered = prompts.assetPrompt(kind, style = "anime", description = "sakura petals drifting", aspect = "9:16")

            assertTrue(PromptTemplate.placeholders(rendered).isEmpty())
            assertTrue(rendered.contains("anime"))
            assertTrue(rendered.contains("9:16"))
        }
    }

    @Test
    fun decorationPromptMentionsTransparentAndGlowMentionsBlack() {
        val decoration = prompts.assetPrompt(AssetKind.DECORATION, style = "anime", description = "sakura petals", aspect = "9:16")
        val glow = prompts.assetPrompt(AssetKind.GLOW_TEXTURE, style = "anime", description = "soft pink glow", aspect = "1:1")

        assertTrue(decoration.contains("transparent", ignoreCase = true))
        assertTrue(glow.contains("black", ignoreCase = true))
    }

    @Test
    fun cameraRenderPromptIncludesTheNamedCameraAndWorkflow() {
        val workflow = """{"version":1,"nodes":[{"type":"grade"}],"output":"grade"}"""

        val rendered = prompts.cameraRenderPrompt("Sakura portrait", "soft pink petals", workflow)

        assertTrue(rendered.contains("Sakura portrait"))
        assertTrue(rendered.contains("soft pink petals"))
        assertTrue(rendered.contains(workflow))
    }

    @Test
    fun exampleWorkflowsPassTheValidator() {
        val exampleNames = source.list("camera_architect/examples")
        assertTrue(exampleNames.isNotEmpty())

        exampleNames.forEach { name ->
            val root = Json.parseToJsonElement(source.read("camera_architect/examples/$name")).jsonObject
            val assetIds = root.getValue("assets").jsonArray.map { it.jsonObject.getValue("assetId").jsonPrimitive.long }.toSet()
            val workflow = WorkflowJson.decodeFromJsonElement(CameraWorkflow.serializer(), root.getValue("workflow"))

            val issues = WorkflowValidator.validate(workflow, assetIds)
            assertTrue("$name failed validation: $issues", issues.isEmpty())
        }
    }
}
