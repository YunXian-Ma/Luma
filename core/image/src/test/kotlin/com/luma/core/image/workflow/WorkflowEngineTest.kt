package com.luma.core.image.workflow

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.luma.core.common.LumaError
import com.luma.core.common.LumaException
import com.luma.core.model.camera.EffectConfig
import com.luma.core.workflow.AssetFit
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.BlendMode
import com.luma.core.workflow.BlendNode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.GlowNode
import com.luma.core.workflow.GradeNode
import com.luma.core.workflow.PHOTO
import com.luma.core.workflow.Placement
import com.luma.core.workflow.SubjectNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 40x40, blue background with a 20x20 red block centered at [10, 30) x [10, 30). */
private const val SIZE = 40
private const val SUBJECT_FROM = 10
private const val SUBJECT_TO = 30
private const val BLUE = 0xFF0000FF.toInt()
private const val RED = 0xFFFF0000.toInt()
private const val GREEN = 0xFF00FF00.toInt()
private const val MAGENTA = 0xFFFF00FF.toInt()

private fun testPhoto(): Bitmap {
    val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(BLUE)
    val canvas = Canvas(bitmap)
    canvas.drawRect(
        SUBJECT_FROM.toFloat(),
        SUBJECT_FROM.toFloat(),
        SUBJECT_TO.toFloat(),
        SUBJECT_TO.toFloat(),
        Paint().apply { color = RED },
    )
    return bitmap
}

/** Opaque mask matching [testPhoto]'s red block; everything else is transparent. */
private fun subjectMask(): Bitmap {
    val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawRect(
        SUBJECT_FROM.toFloat(),
        SUBJECT_FROM.toFloat(),
        SUBJECT_TO.toFloat(),
        SUBJECT_TO.toFloat(),
        Paint().apply { color = Color.WHITE },
    )
    return bitmap
}

private fun solidBitmap(w: Int, h: Int, color: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(color)
    return bitmap
}

/** A 40x40, mostly transparent bitmap with a small opaque [color] square at its center. */
private fun centeredDecoration(color: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawRect(17f, 17f, 23f, 23f, Paint().apply { this.color = color })
    return bitmap
}

private val fakeSegmenter = SubjectSegmenter { subjectMask() }
private val throwingSegmenter = SubjectSegmenter { throw LumaException(LumaError.NO_PERSON) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WorkflowEngineTest {

    @Test
    fun backgroundReplacementKeepsSubjectInsideAndShowsAssetOutside() {
        val assets = AssetBitmaps { assetId, _ -> if (assetId == 1L) solidBitmap(10, 10, GREEN) else error("unexpected asset") }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                AssetNode(id = "bg", assetId = 1L, fit = AssetFit.COVER),
                BlendNode(id = "out", inputs = listOf("bg", "subject")),
            ),
            output = "out",
        )

        val result = engine.render(testPhoto(), workflow)

        assertEquals(RED, result.getPixel(20, 20))
        assertEquals(GREEN, result.getPixel(5, 5))
    }

    @Test
    fun screenGlowBrightensJustOutsideTheSubject() {
        val assets = AssetBitmaps { _, _ -> error("no asset expected") }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                GlowNode(id = "glow", inputs = listOf("subject"), color = 0xFFFFFF, radius = 0.1f, strength = 1f),
                BlendNode(id = "out", inputs = listOf(PHOTO, "glow"), mode = BlendMode.SCREEN),
            ),
            output = "out",
        )

        val result = engine.render(testPhoto(), workflow)

        val justOutside = result.getPixel(SUBJECT_FROM - 1, SIZE / 2)
        assertTrue("expected brightening just outside the subject", Color.red(justOutside) > 0)
        val farCorner = result.getPixel(0, 0)
        assertEquals(BLUE, farCorner)
    }

    @Test
    fun decorationAnchoredToSubjectLandsOnTheSubjectCorner() {
        val assets = AssetBitmaps { assetId, _ -> if (assetId == 2L) centeredDecoration(MAGENTA) else error("unexpected asset") }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                AssetNode(id = "deco", assetId = 2L, fit = AssetFit.STRETCH),
                BlendNode(
                    id = "out",
                    inputs = listOf(PHOTO, "deco"),
                    placement = Placement.SUBJECT,
                    anchorX = 1f,
                    anchorY = 0f,
                ),
            ),
            output = "out",
        )

        val result = engine.render(testPhoto(), workflow)

        // The subject's bounding box is [10, 30) x [10, 30); anchor (1, 0) resolves to (30, 10),
        // shifting the decoration's own center (20, 20) by (+10, -10).
        assertEquals(MAGENTA, result.getPixel(29, 9))
        assertEquals(BLUE, result.getPixel(2, 38))
    }

    @Test
    fun containFitLeavesTransparentBars() {
        val assets = AssetBitmaps { assetId, _ -> if (assetId == 3L) solidBitmap(SIZE, SIZE / 2, GREEN) else error("unexpected asset") }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(
            nodes = listOf(AssetNode(id = "asset", assetId = 3L, fit = AssetFit.CONTAIN)),
            output = "asset",
        )

        val result = engine.render(testPhoto(), workflow)

        assertEquals(Color.BLACK, result.getPixel(20, 5))
        assertEquals(GREEN, result.getPixel(20, 20))
    }

    @Test
    fun gradeDesaturates() {
        val assets = AssetBitmaps { _, _ -> error("no asset expected") }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(
            nodes = listOf(GradeNode(id = "graded", inputs = listOf(PHOTO), effect = EffectConfig(saturation = 0f))),
            output = "graded",
        )

        val result = engine.render(testPhoto(), workflow)

        val pixel = result.getPixel(20, 20)
        assertEquals(Color.red(pixel).toDouble(), Color.green(pixel).toDouble(), 1.0)
        assertEquals(Color.green(pixel).toDouble(), Color.blue(pixel).toDouble(), 1.0)
    }

    @Test
    fun noPersonThrowsNoPerson() {
        val assets = AssetBitmaps { _, _ -> error("no asset expected") }
        val engine = WorkflowEngine(throwingSegmenter, assets)
        val workflow = CameraWorkflow(nodes = listOf(SubjectNode(id = "subject")), output = "subject")

        val thrown = assertThrows(LumaException::class.java) { engine.render(testPhoto(), workflow) }

        assertEquals(LumaError.NO_PERSON, thrown.error)
    }

    @Test
    fun missingAssetThrowsReadFailed() {
        val assets = AssetBitmaps { _, _ -> throw LumaException(LumaError.READ_FAILED) }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(nodes = listOf(AssetNode(id = "asset", assetId = 999L)), output = "asset")

        val thrown = assertThrows(LumaException::class.java) { engine.render(testPhoto(), workflow) }

        assertEquals(LumaError.READ_FAILED, thrown.error)
    }

    @Test
    fun outputIsOpaqueAndSameSize() {
        val assets = AssetBitmaps { assetId, _ -> if (assetId == 1L) solidBitmap(10, 10, GREEN) else error("unexpected asset") }
        val engine = WorkflowEngine(fakeSegmenter, assets)
        val workflow = CameraWorkflow(
            nodes = listOf(
                SubjectNode(id = "subject"),
                AssetNode(id = "bg", assetId = 1L, fit = AssetFit.COVER),
                BlendNode(id = "out", inputs = listOf("bg", "subject")),
            ),
            output = "out",
        )
        val photo = testPhoto()

        val result = engine.render(photo, workflow)

        assertEquals(photo.width, result.width)
        assertEquals(photo.height, result.height)
        for (y in 0 until result.height) {
            for (x in 0 until result.width) {
                assertEquals(255, Color.alpha(result.getPixel(x, y)))
            }
        }
    }
}
