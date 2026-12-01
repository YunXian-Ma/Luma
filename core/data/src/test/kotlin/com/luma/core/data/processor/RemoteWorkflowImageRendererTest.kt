package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.creation.provider.ImageGenerationRequest
import com.luma.core.creation.provider.ImageModelClient
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.prompt.PromptSource
import com.luma.core.model.camera.EffectConfig
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.GradeNode
import com.luma.core.workflow.PHOTO
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteWorkflowImageRendererTest {
    @Test
    fun aiCreativeUsesSavedPromptAndOnlyTheCapturedPhoto() = runBlocking {
        val source = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        val prompt = "Keep the person recognizable in a warm coastal sunset."
        var received: ImageGenerationRequest? = null
        var assetReads = 0
        val client = object : ImageModelClient {
            override suspend fun generate(request: ImageGenerationRequest): Bitmap {
                received = request
                return Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }

            override fun close() = Unit
        }
        val renderer = RemoteWorkflowImageRenderer(
            imageClient = client,
            prompts = Prompts(object : PromptSource {
                override fun read(path: String) = "{{camera_name}} {{camera_description}} {{workflow_json}}"
                override fun list(dir: String) = emptyList<String>()
            }),
            imageEncoder = WorkflowImageInputEncoder { "data:image/jpeg;base64,captured" },
            assetImages = WorkflowAssetImageSource {
                assetReads++
                "data:image/png;base64,asset-$it"
            },
        )
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            generationPrompt = prompt,
        )

        val result = renderer.render(source, workflow, "Beach Dream")

        assertEquals(prompt, received?.prompt)
        assertEquals(listOf("data:image/jpeg;base64,captured"), received?.referenceImageDataUrls)
        assertEquals(0, assetReads)
        result.recycle()
        source.recycle()
    }

    @Test
    fun sendsCapturedPhotoAndWorkflowAssetsInNodeOrderToTheImageModel() = runBlocking {
        val source = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        var received: ImageGenerationRequest? = null
        val client = object : ImageModelClient {
            override suspend fun generate(request: ImageGenerationRequest): Bitmap {
                received = request
                return Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }

            override fun close() = Unit
        }
        val renderer = RemoteWorkflowImageRenderer(
            imageClient = client,
            prompts = Prompts(object : PromptSource {
                override fun read(path: String) = "{{camera_name}} {{camera_description}} {{workflow_json}}"
                override fun list(dir: String) = emptyList<String>()
            }),
            imageEncoder = WorkflowImageInputEncoder { "data:image/jpeg;base64,captured" },
            assetImages = WorkflowAssetImageSource { "data:image/png;base64,asset-$it" },
        )
        val workflow = CameraWorkflow(
            nodes = listOf(
                AssetNode("first", assetId = 42),
                AssetNode("second", assetId = 7),
                GradeNode("grade", listOf(PHOTO), EffectConfig.Identity),
            ),
            output = "grade",
        )

        val rendered = renderer.render(source, workflow, "Sakura")

        assertEquals(240, received?.width)
        assertEquals(160, received?.height)
        assertEquals(
            listOf(
                "data:image/jpeg;base64,captured",
                "data:image/png;base64,asset-42",
                "data:image/png;base64,asset-7",
            ),
            received?.referenceImageDataUrls,
        )
        assertTrue(received?.prompt.orEmpty().contains("Sakura"))
        assertTrue(received?.prompt.orEmpty().contains("assetId"))
        rendered.recycle()
        source.recycle()
    }
}
