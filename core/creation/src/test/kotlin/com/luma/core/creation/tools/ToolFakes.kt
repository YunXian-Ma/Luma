package com.luma.core.creation.tools

import android.graphics.Bitmap
import com.luma.core.creation.prompt.FilePromptSource
import com.luma.core.creation.prompt.Prompts

internal val testPrompts = Prompts(FilePromptSource())

internal class FakeAssetService(private val failure: Exception? = null) : AssetProcessingService {
    override val adapterKey = "fake"
    var lastPrompt: String? = null

    override suspend fun generate(spec: AssetSpec, prompt: String): Bitmap {
        failure?.let { throw it }
        lastPrompt = prompt
        return Bitmap.createBitmap(spec.width.coerceAtMost(8), spec.height.coerceAtMost(8), Bitmap.Config.ARGB_8888)
    }
}

internal class FakeAssetStore : AssetStore {
    val saved = mutableListOf<Pair<String, GeneratedAsset>>()

    override suspend fun save(bitmap: Bitmap, spec: AssetSpec, adapterKey: String, draftKey: String): GeneratedAsset {
        val asset = GeneratedAsset(saved.size + 1L, spec.kind, spec.width, spec.height, spec.description)
        saved += draftKey to asset
        return asset
    }

    override suspend fun list(draftKey: String): List<GeneratedAsset> = saved.filter { it.first == draftKey }.map { it.second }
}

internal fun dispatcherWith(service: AssetProcessingService = FakeAssetService(), store: FakeAssetStore = FakeAssetStore()) =
    ToolDispatcher(ToolRegistry(listOf(GenerateAssetTool(testPrompts, service, store), ListAssetsTool(testPrompts, store))))
