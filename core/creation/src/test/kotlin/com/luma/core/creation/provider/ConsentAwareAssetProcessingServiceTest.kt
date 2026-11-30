package com.luma.core.creation.provider

import android.graphics.Bitmap
import com.luma.core.creation.tools.AssetProcessingService
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.model.camera.AssetKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsentAwareAssetProcessingServiceTest {
    @Test
    fun routesAssetGenerationOnlyToTheConsentSelectedService() = runBlocking {
        var localCalls = 0
        var remoteCalls = 0
        val local = testService("procedural") { localCalls++ }
        val remote = testService("image_model") { remoteCalls++ }
        val service = ConsentAwareAssetProcessingService(local, remote) { false }
        val spec = AssetSpec(AssetKind.BACKGROUND, "film", "grainy sky")

        assertEquals("procedural", service.adapterKey)
        service.generate(spec, "local prompt").recycle()
        assertEquals(1, localCalls)
        assertEquals(0, remoteCalls)

        val onlineService = ConsentAwareAssetProcessingService(local, remote) { true }
        assertEquals("image_model", onlineService.adapterKey)
        onlineService.generate(spec, "remote prompt").recycle()
        assertEquals(1, localCalls)
        assertEquals(1, remoteCalls)
    }

    private fun testService(key: String, onGenerate: () -> Unit) = object : AssetProcessingService {
        override val adapterKey = key
        override suspend fun generate(spec: AssetSpec, prompt: String): Bitmap {
            onGenerate()
            return Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        }
    }
}
