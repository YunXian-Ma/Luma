package com.luma.core.model.camera

import com.luma.core.common.LumaError
import com.luma.core.model.camera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraDeletionTest {
    private fun custom() = camera("custom-1", CameraKind.EFFECT).copy(isUserCreated = true)

    @Test
    fun builtInCamerasAreLocked() {
        BuiltInCameraKey.all.forEach { key ->
            assertEquals(key, LumaError.CAMERA_BUILT_IN, CameraDeletion.check(camera(key, CameraKind.STANDARD), otherAppliedUnlockedCount = 5))
        }
    }

    @Test
    fun onlyAppliedCameraCannotBeDeleted() {
        assertEquals(LumaError.CAMERA_LAST_APPLIED, CameraDeletion.check(custom(), otherAppliedUnlockedCount = 0))
    }

    @Test
    fun appliedCameraWithOthersCanBeDeleted() {
        assertNull(CameraDeletion.check(custom(), otherAppliedUnlockedCount = 1))
    }

    @Test
    fun hiddenCameraCanBeDeletedEvenWhenAlone() {
        assertNull(CameraDeletion.check(custom().copy(isEnabled = false), otherAppliedUnlockedCount = 0))
    }

    @Test
    fun lockedCameraCanBeDeleted() {
        assertNull(CameraDeletion.check(custom().copy(isUnlocked = false), otherAppliedUnlockedCount = 0))
    }
}
