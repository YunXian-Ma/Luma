package com.luma.core.creation.tools

import com.luma.core.creation.prompt.FilePromptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolPromptsTest {
    @Test
    fun everyRegisteredToolHasADescriptionFileAndViceVersa() {
        val registry = ToolRegistry(listOf(GenerateAssetTool(testPromptsNoAndroid, NoService, NoStore), ListAssetsTool(testPromptsNoAndroid, NoStore)))
        val registered = registry.definitions().map { it.name }.toSet()
        val files = FilePromptSource().list("camera_architect/tools").filter { it.endsWith(".v1.md") }.map { it.removeSuffix(".v1.md") }.toSet()
        assertEquals(files, registered)
        registry.definitions().forEach { assertTrue("${it.name} description is empty", it.description.isNotBlank()) }
    }
}

private val testPromptsNoAndroid = com.luma.core.creation.prompt.Prompts(FilePromptSource())

private object NoService : AssetProcessingService {
    override val adapterKey = "none"
    override suspend fun generate(spec: AssetSpec, prompt: String) = error("not used")
}

private object NoStore : AssetStore {
    override suspend fun save(bitmap: android.graphics.Bitmap, spec: AssetSpec, adapterKey: String, draftKey: String) = error("not used")
    override suspend fun list(draftKey: String) = emptyList<GeneratedAsset>()
}
