package com.luma.feature.gallery.set

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSetDialVisibilityTest {
    @Test
    fun hidesDialWhenNoCompatibleCameraExists() {
        assertFalse(shouldShowPhotoSetDial(cameraCount = 0, initialSelectionPending = false, initialAssetUnavailable = false))
    }

    @Test
    fun showsDialWhenCompatibleCamerasAreLoaded() {
        assertTrue(shouldShowPhotoSetDial(cameraCount = 2, initialSelectionPending = false, initialAssetUnavailable = false))
    }
}
