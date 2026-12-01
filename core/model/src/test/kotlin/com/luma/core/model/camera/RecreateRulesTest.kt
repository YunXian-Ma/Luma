package com.luma.core.model.camera

import com.luma.core.model.camera
import com.luma.core.model.media.MediaKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecreateRulesTest {
    private val native = camera(BuiltInCameraKey.NATIVE, CameraKind.STANDARD)
    private val cutout = camera(BuiltInCameraKey.CUTOUT, CameraKind.AI)
    private val grid = camera(BuiltInCameraKey.NINE_GRID, CameraKind.SPLIT)
    private val gif = camera(BuiltInCameraKey.GIF, CameraKind.GIF)
    private val sticker = camera(BuiltInCameraKey.STICKER_SUMMER_SKY, CameraKind.AI)

    @Test
    fun stillImagesAcceptCutoutGridAndEffects() {
        assertFalse(RecreateRules.canRecreate(native, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(grid, MediaKind.IMAGE))
        assertFalse(RecreateRules.canRecreate(gif, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(sticker, MediaKind.IMAGE))
    }

    @Test
    fun videosAcceptCutoutGridAndGifButNotEffects() {
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.VIDEO))
        assertTrue(RecreateRules.canRecreate(grid, MediaKind.VIDEO))
        assertTrue(RecreateRules.canRecreate(gif, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(sticker, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(native, MediaKind.VIDEO))
    }

    @Test
    fun gifsCannotBeRecreated() {
        listOf(native, cutout, grid, gif, sticker).forEach { assertFalse(RecreateRules.canRecreate(it, MediaKind.GIF)) }
    }

    @Test
    fun allBundledAiAndStickerPresetsAcceptImagesOnly() {
        val aiPresets = listOf(
            BuiltInCameraKey.AI_SUMMER_CARTOON,
            BuiltInCameraKey.AI_SAKURA_CITY,
            BuiltInCameraKey.AI_TROPICAL_ISLAND,
        ).map { camera(it, CameraKind.AI) }
        val stickerPresets = listOf(
            BuiltInCameraKey.STICKER_SUMMER_SKY,
            BuiltInCameraKey.STICKER_SAKURA_CITY,
            BuiltInCameraKey.STICKER_TROPICAL_ISLAND,
        ).map { camera(it, CameraKind.AI) }

        (aiPresets + stickerPresets).forEach { preset ->
            assertTrue("${preset.key} should support image sources", RecreateRules.canRecreate(preset, MediaKind.IMAGE))
            assertFalse("${preset.key} should reject video sources", RecreateRules.canRecreate(preset, MediaKind.VIDEO))
            assertFalse("${preset.key} should reject GIF sources", RecreateRules.canRecreate(preset, MediaKind.GIF))
        }
    }

    @Test
    fun userCreatedEffectCameraIsNotOffered() {
        val customEffect = camera("custom-effect", CameraKind.EFFECT).copy(isUserCreated = true)
        assertFalse(RecreateRules.canRecreate(customEffect, MediaKind.IMAGE))
    }

    @Test
    fun builtInCutoutStillWorks() {
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.VIDEO))
    }
}
