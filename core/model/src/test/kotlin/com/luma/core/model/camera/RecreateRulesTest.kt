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
    private val effect = camera("custom-1", CameraKind.EFFECT)

    @Test
    fun stillImagesAcceptCutoutGridAndEffects() {
        assertFalse(RecreateRules.canRecreate(native, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(grid, MediaKind.IMAGE))
        assertFalse(RecreateRules.canRecreate(gif, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(effect, MediaKind.IMAGE))
    }

    @Test
    fun videosAcceptCutoutGridAndGifButNotEffects() {
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.VIDEO))
        assertTrue(RecreateRules.canRecreate(grid, MediaKind.VIDEO))
        assertTrue(RecreateRules.canRecreate(gif, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(effect, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(native, MediaKind.VIDEO))
    }

    @Test
    fun gifsCannotBeRecreated() {
        listOf(native, cutout, grid, gif, effect).forEach { assertFalse(RecreateRules.canRecreate(it, MediaKind.GIF)) }
    }

    @Test
    fun customAiCameraAcceptsImagesOnly() {
        val customAi = camera("custom-ai-1", CameraKind.AI).copy(isUserCreated = true)
        assertTrue(RecreateRules.canRecreate(customAi, MediaKind.IMAGE))
        assertFalse(RecreateRules.canRecreate(customAi, MediaKind.VIDEO))
        assertFalse(RecreateRules.canRecreate(customAi, MediaKind.GIF))
    }

    @Test
    fun builtInCutoutStillWorks() {
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.IMAGE))
        assertTrue(RecreateRules.canRecreate(cutout, MediaKind.VIDEO))
    }
}
