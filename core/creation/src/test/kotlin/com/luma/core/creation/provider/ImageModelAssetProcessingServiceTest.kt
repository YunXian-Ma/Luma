package com.luma.core.creation.provider

import android.graphics.Bitmap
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
class ImageModelAssetProcessingServiceTest {
    @Test
    fun sendsRenderedPromptAndRequestedAssetDimensionsToImageModel() = runBlocking {
        var received: ImageGenerationRequest? = null
        val client = object : ImageModelClient {
            override suspend fun generate(request: ImageGenerationRequest): Bitmap {
                received = request
                return Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }

            override fun close() = Unit
        }
        val service = ImageModelAssetProcessingService(client)
        val spec = AssetSpec(AssetKind.DECORATION, "sakura", "falling petals", width = 300, height = 500)

        service.generate(spec, "Draw pink transparent petals").recycle()

        assertEquals(
            ImageGenerationRequest("Draw pink transparent petals", 300, 500),
            received,
        )
    }
}
