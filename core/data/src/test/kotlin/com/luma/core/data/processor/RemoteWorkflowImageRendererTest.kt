package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.luma.core.creation.prompt.PromptSource
import com.luma.core.creation.prompt.Prompts
import com.luma.core.creation.provider.ImageGenerationRequest
import com.luma.core.creation.provider.ImageModelClient
import com.luma.core.image.workflow.FaceLocator
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.AIInputMode
import com.luma.core.workflow.SpriteSheet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class RemoteWorkflowImageRendererTest {
    private var received: ImageGenerationRequest? = null
    private val encodedSizes = mutableListOf<Pair<Int, Int>>()
    private var segmentations = 0

    @Test
    fun sendsTheFaceCropThenTheTemplateAndOutputsTheTemplateAspect() = runBlocking {
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }

        val result = renderer(FaceLocator { Rect(100, 50, 220, 170) }).render(source, aiWorkflow())

        assertEquals(listOf(120 to 120), encodedSizes)
        assertEquals(0, segmentations)
        assertEquals(listOf("data:image/jpeg;base64,face", "data:image/jpeg;base64,template-1007"), received?.referenceImageDataUrls)
        assertEquals("rules\n抱猫的贵族", received?.prompt)
        assertEquals(1024 to 1536, received!!.width to received!!.height)
        assertEquals(1024 to 1536, result.width to result.height)
        source.recycle()
    }

    @Test
    fun fallsBackToTheTransparentCutoutWhenNoFaceIsVisible() = runBlocking {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }

        renderer(FaceLocator { null }).render(source, aiWorkflow())

        assertEquals(1, segmentations)
        assertEquals("data:image/png;base64,cutout", received?.referenceImageDataUrls?.first())
        source.recycle()
    }

    @Test
    fun fullPhotoModeSendsOnlyTheOriginalPhotoWithoutCutoutOrTemplate() = runBlocking {
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            generationPrompt = "夸张的循环梗图",
            includeReferenceImage = false,
            aiInputMode = AIInputMode.FULL_PHOTO,
            sprite = SpriteSheet(rows = 5, columns = 4, frameMs = 120),
        )

        renderer(FaceLocator { error("Full photo mode must not detect or crop a face") }).render(source, workflow)

        assertEquals(listOf(400 to 300), encodedSizes)
        assertEquals(0, segmentations)
        assertEquals(listOf("data:image/jpeg;base64,face"), received?.referenceImageDataUrls)
        assertEquals(1024 to 1536, received!!.width to received!!.height)
        assertTrue(received!!.prompt.contains("夸张的循环梗图"))
        source.recycle()
    }

    @Test
    fun personCutoutModeDoesNotUseTheFaceCrop() = runBlocking {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val workflow = aiWorkflow().copy(aiInputMode = AIInputMode.PERSON_CUTOUT)

        renderer(FaceLocator { error("Person cutout mode must not detect or crop a face") }).render(source, workflow)

        assertEquals(1, segmentations)
        assertEquals("data:image/png;base64,cutout", received?.referenceImageDataUrls?.first())
        source.recycle()
    }

    @Test
    fun promptOnlyCameraUsesItsInstalledPackPrompt() = runBlocking {
        val source = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val workflow = CameraWorkflow(
            nodes = emptyList(),
            output = "",
            mode = CameraWorkflowMode.AI_CREATIVE,
            promptPackKey = "meme-pack",
            includeReferenceImage = false,
            aiInputMode = AIInputMode.FULL_PHOTO,
            sprite = SpriteSheet(rows = 5, columns = 4),
        )

        renderer(FaceLocator { error("Full photo mode must not detect or crop a face") }).render(source, workflow)

        assertTrue(received!!.prompt.contains("来自资源包的剧情"))
        assertEquals(1, received!!.referenceImageDataUrls.size)
        source.recycle()
    }

    private fun renderer(faceLocator: FaceLocator) = RemoteWorkflowImageRenderer(
        imageClient = object : ImageModelClient {
            override suspend fun generate(request: ImageGenerationRequest): Bitmap {
                received = request
                return Bitmap.createBitmap(request.width, request.height, Bitmap.Config.ARGB_8888)
            }

            override fun close() = Unit
        },
        prompts = Prompts(object : PromptSource {
            override fun read(path: String) = "rules\n{{scene_prompt}}"
            override fun list(dir: String) = emptyList<String>()
        }),
        imageEncoder = object : WorkflowImageInputEncoder {
            override suspend fun dataUrl(bitmap: Bitmap): String {
                encodedSizes += bitmap.width to bitmap.height
                return "data:image/jpeg;base64,face"
            }

            override suspend fun dataUrlWithAlpha(bitmap: Bitmap) = "data:image/png;base64,cutout"
        },
        assetImages = WorkflowAssetImageSource { id -> EncodedImage("data:image/jpeg;base64,template-$id", 1024, 1536) },
        scenePrompts = object : AIReferencePromptSource {
            override fun promptFor(assetId: Long) = if (assetId == 1007L) "  抱猫的贵族  " else null
            override fun promptForPack(cameraKey: String) =
                if (cameraKey == "meme-pack") "来自资源包的剧情" else null
        },
        faceLocator = faceLocator,
        subjectSegmenter = SubjectSegmenter { photo ->
            segmentations++
            Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).apply {
                for (y in 2..7) for (x in 2..7) setPixel(x, y, Color.RED)
            }
        },
    )

    private fun aiWorkflow() = CameraWorkflow(
        nodes = emptyList(),
        output = "",
        mode = CameraWorkflowMode.AI_CREATIVE,
        referenceImageAssetId = 1007,
    )
}
