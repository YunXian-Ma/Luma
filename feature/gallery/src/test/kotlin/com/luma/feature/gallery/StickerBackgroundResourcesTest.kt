package com.luma.feature.gallery

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.luma.core.image.workflow.AssetBitmaps
import com.luma.core.image.workflow.SubjectSegmenter
import com.luma.core.image.workflow.WorkflowEngine
import com.luma.core.workflow.AssetFit
import com.luma.core.workflow.AssetNode
import com.luma.core.workflow.BlendNode
import com.luma.core.workflow.CameraWorkflow
import com.luma.core.workflow.CameraWorkflowMode
import com.luma.core.workflow.SubjectNode
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StickerBackgroundResourcesTest {
    @Test
    fun resourcePacksContainOnlyFixedCameraSpecificFiles() {
        val context = RuntimeEnvironment.getApplication()
        listOf(
            "ai-neon-city", "ai-voxel-buddy", "ai-action-figure", "ai-meme-stickers", "ai-renaissance-cat",
            "ai-wanted-poster", "ai-claymation", "ai-gif-dance", "ai-gif-sneeze", "ai-gif-bubblegum",
        ).forEach { cameraKey ->
            val entries = resourcePack(context, cameraKey)
            assertEquals(setOf("reference.png", "prompt.md"), entries.keys)
            assertTrue(entries.getValue("prompt.md").decodeToString().isNotBlank())
        }
        listOf("sticker-summer-sky", "sticker-sakura-city", "sticker-tropical-island").forEach { cameraKey ->
            val entries = resourcePack(context, cameraKey)
            assertEquals(setOf("background.jpg"), entries.keys)
        }
        assertEquals(setOf("prompt.md"), resourcePack(context, "ai-meme-loop-20").keys)
        assertTrue(resourcePack(context, "ai-meme-loop-20").getValue("prompt.md").decodeToString().isNotBlank())
        assertEquals(setOf("prompt.md"), resourcePack(context, "ai-meme-calm-loop-30").keys)
        assertTrue(resourcePack(context, "ai-meme-calm-loop-30").getValue("prompt.md").decodeToString().isNotBlank())
    }

    @Test
    fun everyPackPublishesItsCoverOutsideTheZip() {
        val context = RuntimeEnvironment.getApplication()
        val packs = context.assets.list("camera-packs").orEmpty().map { it.removeSuffix(".zip") }.toSet()
        val covers = context.assets.list("camera-covers").orEmpty().map { it.removeSuffix(".jpg") }.toSet()

        assertTrue(covers.containsAll(packs + setOf("native", "cutout", "nine-grid", "gif")))
    }

    @Test
    fun resourcePackStickerBackgroundsDecodeAtTheirPackagedDimensions() {
        val context = RuntimeEnvironment.getApplication()
        val backgrounds = listOf(
            Background("sticker-summer-sky", 2160, 4680),
            Background("sticker-sakura-city", 2160, 4320),
            Background("sticker-tropical-island", 2160, 3845),
        )

        backgrounds.forEach { background ->
            val bytes = resourcePack(context, background.cameraKey).getValue("background.jpg")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            assertEquals(background.width, bounds.outWidth)
            assertEquals(background.height, bounds.outHeight)

            val sample = BitmapFactory.Options().apply {
                inSampleSize = 16
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, sample)
                ?: error("Packaged background for ${background.cameraKey} could not be decoded")
            listOf(
                bitmap.getPixel(0, 0),
                bitmap.getPixel(bitmap.width - 1, 0),
                bitmap.getPixel(0, bitmap.height - 1),
                bitmap.getPixel(bitmap.width - 1, bitmap.height - 1),
            ).forEach { pixel -> assertEquals(255, Color.alpha(pixel)) }
            bitmap.recycle()
        }
    }

    @Test
    fun packagedStickerBackgroundsCoverCapturedCanvasesWithoutDistortingSubject() {
        val captures = listOf(
            Capture("sticker-summer-sky", 1280, 1792),
            Capture("sticker-tropical-island", 1080, 1440),
        )

        captures.forEach { capture ->
            val backgroundBytes = resourcePack(RuntimeEnvironment.getApplication(), capture.cameraKey).getValue("background.jpg")
            val background = BitmapFactory.decodeByteArray(
                backgroundBytes,
                0,
                backgroundBytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = 16
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )             ?: error("Packaged background for ${capture.cameraKey} could not be decoded")
            val left = capture.width / 3
            val right = capture.width * 2 / 3
            val top = capture.height / 4
            val bottom = capture.height * 3 / 4
            val photo = Bitmap.createBitmap(capture.width, capture.height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.BLUE)
                Canvas(this).drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), Paint().apply { color = Color.RED })
            }
            val mask = Bitmap.createBitmap(capture.width, capture.height, Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), Paint().apply { color = Color.WHITE })
            }
            val engine = WorkflowEngine(
                SubjectSegmenter { mask },
                AssetBitmaps { assetId, _ ->
                    assertEquals(1L, assetId)
                    background
                },
            )
            val workflow = CameraWorkflow(
                nodes = listOf(
                    SubjectNode(id = "subject"),
                    AssetNode(id = "background", assetId = 1L, fit = AssetFit.COVER),
                    BlendNode(id = "output", inputs = listOf("background", "subject"), harmonize = false),
                ),
                output = "output",
                mode = CameraWorkflowMode.LOCAL_STICKER,
            )

            val result = engine.render(photo, workflow)
            val expectedBackground = fitCover(background, capture.width, capture.height)

            assertEquals(capture.width, result.width)
            assertEquals(capture.height, result.height)
            listOf(
                0 to 0,
                capture.width - 1 to 0,
                0 to capture.height - 1,
                capture.width - 1 to capture.height - 1,
            ).forEach { (x, y) ->
                assertEquals(expectedBackground.getPixel(x, y), result.getPixel(x, y))
            }
            val redBounds = findColorBounds(result, Color.RED)
            assertEquals(left, redBounds[0])
            assertEquals(top, redBounds[1])
            assertEquals(right - 1, redBounds[2])
            assertEquals(bottom - 1, redBounds[3])

            result.recycle()
            expectedBackground.recycle()
            photo.recycle()
            mask.recycle()
            background.recycle()
        }
    }

    private fun fitCover(source: Bitmap, width: Int, height: Int): Bitmap {
        val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
        val scaledWidth = ceil(source.width * scale).toInt().coerceAtLeast(width)
        val scaledHeight = ceil(source.height * scale).toInt().coerceAtLeast(height)
        val left = ((scaledWidth - width) / 2f).roundToInt().coerceIn(0, scaledWidth - width)
        val top = ((scaledHeight - height) / 2f).roundToInt().coerceIn(0, scaledHeight - height)
        val scaled = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true)
        return Bitmap.createBitmap(scaled, left, top, width, height).also {
            if (scaled !== source) scaled.recycle()
        }
    }

    private fun findColorBounds(bitmap: Bitmap, color: Int): IntArray {
        var minX = bitmap.width
        var minY = bitmap.height
        var maxX = -1
        var maxY = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) == color) {
                    minX = minOf(minX, x)
                    minY = minOf(minY, y)
                    maxX = maxOf(maxX, x)
                    maxY = maxOf(maxY, y)
                }
            }
        }
        return intArrayOf(minX, minY, maxX, maxY)
    }

    private fun resourcePack(context: android.content.Context, cameraKey: String): Map<String, ByteArray> =
        context.assets.open("camera-packs/$cameraKey.zip").use { input ->
            ZipInputStream(input).use { zip ->
                buildMap {
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (!entry.isDirectory) put(entry.name, zip.readBytes())
                        zip.closeEntry()
                    }
                }
            }
        }

    private data class Background(val cameraKey: String, val width: Int, val height: Int)

    private data class Capture(val cameraKey: String, val width: Int, val height: Int)
}
