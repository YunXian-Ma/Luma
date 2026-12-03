package com.luma.core.data.processor

import android.graphics.Bitmap
import com.luma.core.creation.provider.ImageGenerationRequest
import com.luma.core.creation.provider.ImageModelClient
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.prompt.PromptSource
import com.luma.core.image.workflow.SubjectSegmenter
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
    fun aiCreativeSendsTheCutoutAndItsExampleImageInsteadOfTheOriginalPhoto() = runBlocking {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.RED)
        }
        val prompt = "Replace the person in the example with the cutout subject."
        var received: ImageGenerationRequest? = null
        var segmentationCalls = 0
        var encodedCutoutSize: Pair<Int, Int>? = null
        var referenceAssetId: Long? = null
        var originalPhotoEncodes = 0
        val subjectSegmenter = SubjectSegmenter { photo ->
            segmentationCalls++
            Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).apply {
                for (y in 2..7) {
                    for (x in 2..7) setPixel(x, y, photo.getPixel(x, y))
                }
            }
        }
        val client = object : ImageModelClient {
            override suspend fun generate(request: ImageGenerationRequest): Bitmap {
                received = request
                return Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }

            override fun close() = Unit
        }
        val renderer = RemoteWorkflowImageRenderer(
            imageClient = client,
            aiReferencePrompts = AIReferencePromptSource { assetId ->
                if (assetId == 1004L) "Use the neon city reference composition." else null
            },
            prompts = Prompts(object : PromptSource {
                override fun read(path: String) = "{{camera_name}} {{camera_description}} {{workflow_json}}"
                override fun list(dir: String) = emptyList<String>()
            }),
            imageEncoder = object : WorkflowImageInputEncoder {
                override suspend fun dataUrl(bitmap: Bitmap): String {
                    originalPhotoEncodes++
                    return "data:image/jpeg;base64,original"
                }
                override suspend fun dataUrlWithAlpha(bitmap: Bitmap): String {
                    encodedCutoutSize = bitmap.width to bitmap.height
                    return "data:image/png;base64,person-cutout"
                }
            },
            assetImages = WorkflowAssetImageSource { assetId ->
                referenceAssetId = assetId
                "data:image/png;base64,reference-$assetId"
            },
            subjectSegmenter = subjectSegmenter,
        )
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            generationPrompt = "This stale database prompt must not override the resource pack.",
            referenceImageAssetId = 1004,
        )

        val result = renderer.render(source, workflow, "Neon city")

        assertEquals(1, segmentationCalls)
        assertEquals(6 to 6, encodedCutoutSize)
        assertEquals(6, received?.width)
        assertEquals(6, received?.height)
        assertEquals(6, result.width)
        assertEquals(6, result.height)
        assertEquals(1004L, referenceAssetId)
        assertEquals(0, originalPhotoEncodes)
        assertEquals("Use the neon city reference composition.", received?.prompt)
        assertEquals(
            listOf("data:image/png;base64,person-cutout", "data:image/png;base64,reference-1004"),
            received?.referenceImageDataUrls,
        )
        result.recycle()
        source.recycle()
    }

    @Test
    fun sendsCapturedPhotoAndWorkflowAssetsInNodeOrderToTheImageModel() = runBlocking {
        val source = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        var received: ImageGenerationRequest? = null
        var segmentationCalls = 0
        val client = object : ImageModelClient {
            override suspend fun generate(request: ImageGenerationRequest): Bitmap {
                received = request
                return Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }

            override fun close() = Unit
        }
        val renderer = RemoteWorkflowImageRenderer(
            imageClient = client,
            aiReferencePrompts = AIReferencePromptSource { null },
            prompts = Prompts(object : PromptSource {
                override fun read(path: String) = "{{camera_name}} {{camera_description}} {{workflow_json}}"
                override fun list(dir: String) = emptyList<String>()
            }),
            imageEncoder = WorkflowImageInputEncoder { "data:image/jpeg;base64,captured" },
            assetImages = WorkflowAssetImageSource { "data:image/png;base64,asset-$it" },
            subjectSegmenter = SubjectSegmenter { photo ->
                segmentationCalls++
                photo.copy(Bitmap.Config.ARGB_8888, false)
            },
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
        assertEquals(0, segmentationCalls)
        assertTrue(received?.prompt.orEmpty().contains("Sakura"))
        assertTrue(received?.prompt.orEmpty().contains("assetId"))
        rendered.recycle()
        source.recycle()
    }
}
