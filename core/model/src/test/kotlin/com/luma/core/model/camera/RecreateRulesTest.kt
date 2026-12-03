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
    private val sticker = camera("sticker-summer-sky", CameraKind.AI)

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
    fun anyResourcePackCameraAcceptsImagesOnlyWithoutCodeChanges() {
        val newlyAddedPack = camera("ai-brand-new-template", CameraKind.AI)

        assertTrue(RecreateRules.canRecreate(newlyAddedPack, MediaKind.IMAGE))
        assertFalse(RecreateRules.canRecreate(newlyAddedPack, MediaKind.VIDEO))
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
