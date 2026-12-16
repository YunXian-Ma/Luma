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
private const val BLEND_SIZE = 8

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

private fun renderBlend(
    top: Bitmap,
    mode: BlendMode,
    opacity: Float = 1f,
    scale: Float = 1f,
    rotationDeg: Float = 0f,
): Bitmap {
    val base = solidBitmap(BLEND_SIZE, BLEND_SIZE, 0xFF204060.toInt())
    return WorkflowEngine(fakeSegmenter) { _, _ -> top }.render(
        base,
        CameraWorkflow(
            nodes = listOf(
                AssetNode(id = "top", assetId = 1L, fit = AssetFit.STRETCH),
                BlendNode(
                    id = "out",
                    inputs = listOf(PHOTO, "top"),
                    mode = mode,
                    opacity = opacity,
                    scale = scale,
                    rotationDeg = rotationDeg,
                ),
            ),
            output = "out",
        ),
    )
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

        val subject = result.getPixel(20, 20)
        assertTrue(Color.red(subject) in 1..254)
        assertEquals(0, Color.green(subject))
        assertEquals(0, Color.blue(subject))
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
    fun addBlendAddsChannels() {
        val result = renderBlend(solidBitmap(BLEND_SIZE, BLEND_SIZE, 0xFF102030.toInt()), BlendMode.ADD)

        assertEquals(0xFF306090.toInt(), result.getPixel(4, 4))
    }

    @Test
    fun multiplyBlendKeepsBaseUnderTransparentTopPixels() {
        val top = Bitmap.createBitmap(BLEND_SIZE, BLEND_SIZE, Bitmap.Config.ARGB_8888).apply {
            setPixel(4, 4, 0xFF80FF80.toInt())
        }

        val result = renderBlend(top, BlendMode.MULTIPLY)

        assertEquals(0xFF204060.toInt(), result.getPixel(0, 0))
        assertEquals(0xFF104030.toInt(), result.getPixel(4, 4))
    }

    @Test
    fun multiplyBlendOpacityInterpolatesFromNeutralWhite() {
        val top = solidBitmap(BLEND_SIZE, BLEND_SIZE, 0xFF80FF80.toInt())

        val result = renderBlend(top, BlendMode.MULTIPLY, opacity = 0.5f)
        val pixel = result.getPixel(4, 4)

        assertEquals(24, Color.red(pixel))
        assertEquals(64, Color.green(pixel))
        assertEquals(72, Color.blue(pixel))
    }

    @Test
    fun normalBlendOpacityInterpolatesBetweenBaseAndTop() {
        val top = solidBitmap(BLEND_SIZE, BLEND_SIZE, RED)

        val result = renderBlend(top, BlendMode.NORMAL, opacity = 0.5f)
        val pixel = result.getPixel(4, 4)

        assertEquals(144, Color.red(pixel))
        assertEquals(32.0, Color.green(pixel).toDouble(), 1.0)
        assertEquals(48.0, Color.blue(pixel).toDouble(), 1.0)
    }

    @Test
    fun scaleShrinksTheAssetAroundItsCenter() {
        val top = solidBitmap(BLEND_SIZE, BLEND_SIZE, GREEN)

        val result = renderBlend(top, BlendMode.NORMAL, scale = 0.5f)

        assertEquals(GREEN, result.getPixel(4, 4))
        assertEquals(0xFF204060.toInt(), result.getPixel(0, 0))
    }

    @Test
    fun rotationMovesAnOffCenterMarkerAroundTheCanvasCenter() {
        val top = Bitmap.createBitmap(BLEND_SIZE, BLEND_SIZE, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawRect(5f, 1f, 7f, 3f, Paint().apply { color = RED })
        }

        val result = renderBlend(top, BlendMode.NORMAL, rotationDeg = 90f)

        assertEquals(RED, result.getPixel(6, 6))
        assertEquals(0xFF204060.toInt(), result.getPixel(6, 1))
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

    @Test
    fun stickerCoverFitsPresetCaptureSizesWithoutStretchingSubject() {
        data class Capture(val width: Int, val height: Int, val backgroundWidth: Int, val backgroundHeight: Int)

        listOf(
            Capture(1280, 1792, 216, 468),
            Capture(1080, 1440, 216, 384),
        ).forEach { capture ->
            val left = capture.width / 3
            val right = capture.width * 2 / 3
            val top = capture.height / 4
            val bottom = capture.height * 3 / 4
            val photo = Bitmap.createBitmap(capture.width, capture.height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(BLUE)
                Canvas(this).drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), Paint().apply { color = RED })
            }
            val mask = Bitmap.createBitmap(capture.width, capture.height, Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), Paint().apply { color = Color.WHITE })
            }
            val background = solidBitmap(capture.backgroundWidth, capture.backgroundHeight, GREEN)
            val engine = WorkflowEngine(
                SubjectSegmenter { mask },
                AssetBitmaps { assetId, _ -> if (assetId == 10L) background else error("unexpected asset") },
            )
            val workflow = CameraWorkflow(
                nodes = listOf(
                    SubjectNode(id = "subject"),
                    AssetNode(id = "background", assetId = 10L, fit = AssetFit.COVER),
                    BlendNode(id = "output", inputs = listOf("background", "subject"), harmonize = false),
                ),
                output = "output",
            )

            val result = engine.render(photo, workflow)

            assertEquals(capture.width, result.width)
            assertEquals(capture.height, result.height)
            listOf(
                result.getPixel(0, 0),
                result.getPixel(capture.width - 1, 0),
                result.getPixel(0, capture.height - 1),
                result.getPixel(capture.width - 1, capture.height - 1),
            ).forEach { assertEquals(GREEN, it) }

            var minX = capture.width
            var minY = capture.height
            var maxX = -1
            var maxY = -1
            for (y in 0 until capture.height) {
                for (x in 0 until capture.width) {
                    if (result.getPixel(x, y) == RED) {
                        minX = minOf(minX, x)
                        minY = minOf(minY, y)
                        maxX = maxOf(maxX, x)
                        maxY = maxOf(maxY, y)
                    }
                }
            }
            assertEquals(left, minX)
            assertEquals(top, minY)
            assertEquals(right - 1, maxX)
            assertEquals(bottom - 1, maxY)

            result.recycle()
            photo.recycle()
            mask.recycle()
            background.recycle()
        }
    }
}
