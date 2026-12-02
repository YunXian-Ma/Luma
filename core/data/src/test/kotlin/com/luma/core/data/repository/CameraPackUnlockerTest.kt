package com.luma.core.data.repository

import com.luma.core.common.LumaError
import com.luma.core.common.LumaResult
import com.luma.core.model.camera.CameraKind
import com.luma.core.model.camera.CameraProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraPackUnlockerTest {
    @Test
    fun installsPackBeforePersistingUnlock() = runBlocking {
        val events = mutableListOf<String>()
        val unlocker = CameraPackUnlocker(
            installPack = { key ->
                events += "install:$key"
                LumaResult.Ok(Unit)
            },
            markUnlocked = { id ->
                events += "unlock:$id"
                LumaResult.Ok(Unit)
            },
        )

        val result = unlocker.unlock(aiCamera())

        assertEquals(LumaResult.Ok(Unit), result)
        assertEquals(listOf("install:ai-summer-cartoon", "unlock:6"), events)
    }

    @Test
    fun doesNotUnlockCameraWhenPackageInstallationFails() = runBlocking {
        val events = mutableListOf<String>()
        val installFailure = LumaResult.Err(LumaError.ASSET_FAILED)
        val unlocker = CameraPackUnlocker(
            installPack = { key ->
                events += "install:$key"
                installFailure
            },
            markUnlocked = { id ->
                events += "unlock:$id"
                LumaResult.Ok(Unit)
            },
        )

        val result = unlocker.unlock(aiCamera())

        assertEquals(installFailure, result)
        assertEquals(listOf("install:ai-summer-cartoon"), events)
    }

    private fun aiCamera() = CameraProfile(
        id = 6,
        key = "ai-summer-cartoon",
        isUserCreated = false,
        kind = CameraKind.AI,
        name = "AI Summer",
        description = null,
        baseProfileId = null,
        prompt = null,
        configJson = "{}",
        sortOrder = 50,
        isEnabled = false,
        isUnlocked = false,
    )
}
