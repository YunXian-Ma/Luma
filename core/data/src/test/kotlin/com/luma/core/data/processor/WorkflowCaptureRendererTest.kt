package com.luma.core.data.processor

import android.graphics.Bitmap
import android.graphics.Color
import com.luma.core.common.LumaException
import com.luma.core.image.workflow.AssetBitmaps
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.image.workflow.WorkflowEngine
import com.luma.core.model.camera.EffectConfig
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.BlendNode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.GradeNode
import com.luma.core.workflow.PHOTO
import com.luma.core.workflow.SubjectNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WorkflowCaptureRendererTest {
    @Test
    fun localStickerUsesLocalEngineWhenOnlineAiIsEnabled() = runBlocking {
        val source = portrait()
        val remote = RecordingRemoteRenderer()
        val renderer = renderer(remote, onlineAiEnabled = true)
        val workflow = CameraWorkflow(
            nodes = listOf(
                AssetNode(id = "background", assetId = 1L),
                SubjectNode(id = "person"),
                BlendNode(id = "person_over_background", inputs = listOf("background", "person")),
            ),
            output = "person_over_background",
            mode = CameraWorkflowMode.LOCAL_STICKER,
        )

        val result = renderer.render(source, workflow, "Beach sticker")

        assertEquals(Color.RED, result.getPixel(20, 20))
        assertEquals(0, remote.calls)
        result.recycle()
        source.recycle()
    }

    @Test
    fun aiCreativeFailsWithoutConsentInsteadOfRenderingLocally() = runBlocking {
        val source = portrait()
        val remote = RecordingRemoteRenderer()
        val renderer = renderer(remote, onlineAiEnabled = false)

        val error = assertThrows(LumaException::class.java) {
            runBlocking { renderer.render(source, aiWorkflow(), "AI portrait") }
        }

        assertEquals("AI_CONSENT_REQUIRED", error.error.name)
        assertEquals(0, remote.calls)
        assertEquals(Color.RED, source.getPixel(0, 0))
        source.recycle()
    }

    @Test
    fun aiCreativeFailsWhenRendererIsMissing() = runBlocking {
        val source = portrait()
        val renderer = renderer(remote = null, onlineAiEnabled = true)

        val error = assertThrows(LumaException::class.java) {
            runBlocking { renderer.render(source, aiWorkflow(), "AI portrait") }
        }

        assertEquals("AI_NOT_CONFIGURED", error.error.name)
        assertEquals(Color.RED, source.getPixel(0, 0))
        source.recycle()
    }

    @Test
    fun aiCreativeFailureDoesNotFallbackOrAlterOriginal() = runBlocking {
        val source = portrait()
        val remote = RecordingRemoteRenderer(failure = LumaException(com.luma.core.common.LumaError.AI_SERVICE_FAILED))
        val renderer = renderer(remote, onlineAiEnabled = true)

        val error = assertThrows(LumaException::class.java) {
            runBlocking { renderer.render(source, aiWorkflow(), "AI portrait") }
        }

        assertEquals("AI_SERVICE_FAILED", error.error.name)
        assertEquals(1, remote.calls)
        assertEquals(Color.RED, source.getPixel(0, 0))
        source.recycle()
    }

    @Test
    fun legacyWorkflowStillUsesRemoteRenderer() = runBlocking {
        val source = portrait()
        val remote = RecordingRemoteRenderer()
        val renderer = renderer(remote, onlineAiEnabled = true)
        val workflow = CameraWorkflow(
            nodes = listOf(GradeNode("grade", listOf(PHOTO), EffectConfig.Identity)),
            output = "grade",
        )

        val result = renderer.render(source, workflow, "Legacy camera")

        assertEquals(1, remote.calls)
        assertTrue(remote.lastWorkflow?.generationPrompt == null)
        result.recycle()
        source.recycle()
    }

    private fun renderer(remote: WorkflowImageRenderer?, onlineAiEnabled: Boolean) = WorkflowCaptureRenderer(
        localEngine = WorkflowEngine(
            segmenter = SubjectSegmenter { photo ->
                Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            },
            assets = AssetBitmaps { _, _ ->
                Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
            },
        ),
        remoteRenderer = remote,
        remoteProcessingEnabled = { onlineAiEnabled },
    )

    private fun aiWorkflow() = CameraWorkflow(
        nodes = emptyList(),
        output = "",
        mode = CameraWorkflowMode.AI_CREATIVE,
        generationPrompt = "Soft film portrait with gentle window light",
    )

    private fun portrait() = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }

    private class RecordingRemoteRenderer(
        private val failure: Throwable? = null,
    ) : WorkflowImageRenderer {
        var calls = 0
        var lastWorkflow: CameraWorkflow? = null

        override suspend fun render(source: Bitmap, workflow: CameraWorkflow, cameraName: String): Bitmap {
            calls++
            lastWorkflow = workflow
            failure?.let { throw it }
            return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        }
    }
}
