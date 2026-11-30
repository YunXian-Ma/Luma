package com.luma.core.creation.assets

import android.graphics.Bitmap
import android.graphics.Color
import com.luma.core.creation.tools.AssetSpec
import com.luma.core.model.camera.AssetKind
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
class ProceduralAssetServiceTest {
    private val service = ProceduralAssetService()

    private fun generate(spec: AssetSpec): Bitmap = runBlocking { service.generate(spec, prompt = "unused") }

    private fun samePixels(a: Bitmap, b: Bitmap): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                if (a.getPixel(x, y) != b.getPixel(x, y)) return false
            }
        }
        return true
    }

    @Test
    fun sizeMatchesSpec() {
        val spec = AssetSpec(AssetKind.BACKGROUND, style = "sakura mood", description = "cherry blossom glow", width = 64, height = 48)
        val bitmap = generate(spec)
        assertEquals(64, bitmap.width)
        assertEquals(48, bitmap.height)
    }

    @Test
    fun sameSpecGivesIdenticalPixels() {
        val spec = AssetSpec(AssetKind.DECORATION, style = "sakura mood", description = "cherry blossom petals", width = 64, height = 64)
        assertTrue(samePixels(generate(spec.copy()), generate(spec.copy())))
    }

    @Test
    fun differentStyleGivesDifferentPixels() {
        val base = AssetSpec(AssetKind.BACKGROUND, style = "sakura mood", description = "gradient", width = 64, height = 64)
        val neon = base.copy(style = "neon city")
        assertTrue(!samePixels(generate(base), generate(neon)))
    }

    @Test
    fun backgroundIsFullyOpaque() {
        val spec = AssetSpec(AssetKind.BACKGROUND, style = "energy burst", description = "gradient with light spots", width = 48, height = 48)
        val bitmap = generate(spec)
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                assertEquals(255, Color.alpha(bitmap.getPixel(x, y)))
            }
        }
    }

    @Test
    fun decorationHasTransparentAndOpaquePixels() {
        val spec = AssetSpec(AssetKind.DECORATION, style = "film grain", description = "sparks", width = 64, height = 64)
        val bitmap = generate(spec)
        var sawTransparent = false
        var sawOpaque = false
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                when (Color.alpha(bitmap.getPixel(x, y))) {
                    0 -> sawTransparent = true
                    255 -> sawOpaque = true
                }
            }
        }
        assertTrue(sawTransparent)
        assertTrue(sawOpaque)
    }

    @Test
    fun glowTextureCornerIsOpaqueBlackAndCenterIsBrighter() {
        val spec = AssetSpec(AssetKind.GLOW_TEXTURE, style = "pastel haze", description = "soft radial glow", width = 64, height = 64)
        val bitmap = generate(spec)
        val corner = bitmap.getPixel(0, 0)
        val center = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        assertEquals(Color.BLACK, corner)
        val cornerBrightness = Color.red(corner) + Color.green(corner) + Color.blue(corner)
        val centerBrightness = Color.red(center) + Color.green(center) + Color.blue(center)
        assertTrue(centerBrightness > cornerBrightness)
    }
}
